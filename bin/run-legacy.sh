#!/usr/bin/env bash
# Golden command (parity.goldenCommand): runs the UNMODIFIED legacy COBTUPDT for every
# parity case under modernization/parity/cases/ and writes golden/<case>/.
#
# Legacy runtime off the mainframe:
#   - GnuCOBOL (cobc -std=ibm) for the COBOL.
#   - Open-COBOL-ESQL (OCESQL_HOME, default /opt/ocesql) precompiles EXEC SQL and runs it
#     against PostgreSQL 16 loaded from the legacy DDL and load control files.
#   - bin/legacy-harness/DSNRUN.cbl stands in for "DSN RUN PROGRAM(COBTUPDT)": connect,
#     run, commit at normal end.
#   - The DCLGEN include DCLTRTYP is copied to the build directory with its
#     "EXEC SQL DECLARE ... TABLE" block commented out (Open-COBOL-ESQL cannot parse it;
#     the block declares the table and generates no code). Nothing under app/ is changed.
#
# Golden outputs are never regenerated: a case directory that already has outputs is skipped.
# Usage: bin/run-legacy.sh [case-glob]   (default: poc-*)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CASES_DIR="$ROOT/modernization/parity/cases"
GOLDEN="$ROOT/golden"
GLOB="${1:-poc-*}"
APP="$ROOT/app/app-transaction-type-db2"
OCESQL_HOME="${OCESQL_HOME:-/opt/ocesql}"
PGHOST="${PGHOST:-localhost}" PGPORT="${PGPORT:-5432}"
PGUSER="${PGUSER:-carddemo}" PGPASSWORD="${PGPASSWORD:-carddemo}"
PGADMIN_DB="${PGADMIN_DB:-postgres}"
PGOPTIONS="${PGOPTIONS:--c client_min_messages=warning}"
export PGHOST PGPORT PGUSER PGPASSWORD PGOPTIONS

BUILD="$(mktemp -d /tmp/carddemo-legacy-build.XXXXXX)"
trap 'rm -rf "$BUILD"' EXIT

build_cobtupdt() {
  cp "$APP/cbl/COBTUPDT.cbl" "$BUILD/"
  awk '/EXEC SQL DECLARE/{d=1} d{print "      *" substr($0,8); if ($0 ~ /END-EXEC/) d=0; next} {print}' \
    "$APP/dcl/DCLTRTYP.dcl" > "$BUILD/DCLTRTYP"
  cp "$ROOT/bin/legacy-harness/DSNRUN.cbl" "$BUILD/"
  (
    cd "$BUILD"
    export OCESQL_COPY="$OCESQL_HOME/copy"
    "$OCESQL_HOME/bin/ocesql" COBTUPDT.cbl COBTUPDT.cob >ocesql.log 2>&1
    "$OCESQL_HOME/bin/ocesql" DSNRUN.cbl DSNRUN.cob >>ocesql.log 2>&1
    cobc -std=ibm -x -o cobtupdt -I"$OCESQL_HOME/copy" DSNRUN.cob COBTUPDT.cob \
      -L"$OCESQL_HOME/lib" -locesql 2>cobc.log
  )
}

fresh_db() {
  local db="$1"
  psql -d "$PGADMIN_DB" -qXc "DROP DATABASE IF EXISTS $db" -c "CREATE DATABASE $db" >/dev/null
  local P=(psql -d "$db" -qX -v ON_ERROR_STOP=1)
  "${P[@]}" -c "CREATE SCHEMA carddemo; CREATE SCHEMA sysibm;
                CREATE VIEW sysibm.sysdummy1 AS SELECT 'Y'::char(1) AS ibmreqd;"
  "${P[@]}" -f "$APP/ddl/TRNTYPE.ddl"
  # Db2 names the foreign key in the clause ("FOREIGN KEY name (col)"); PostgreSQL does not.
  sed -E 's/FOREIGN KEY +[A-Z_]+ +\(/FOREIGN KEY (/' "$APP/ddl/TRNTYCAT.ddl" | "${P[@]}"
  "${P[@]}" -f "$APP/ctl/DB2LTTYP.ctl"
  "${P[@]}" -f "$APP/ctl/DB2LTCAT.ctl"
}

built=0
shopt -s nullglob
for src in "$CASES_DIR"/$GLOB/; do
  case_name="$(basename "$src")"
  dest="$GOLDEN/$case_name"
  if [ -d "$dest" ] && find "$dest" -maxdepth 1 -type f | grep -q .; then
    echo "skip $case_name: golden outputs already exist (read-only)"
    continue
  fi
  mkdir -p "$dest/inputs"
  cp -p "$src"/* "$dest/inputs/"
  measured="$(python3 -c 'import json,sys; print(str(json.load(open(sys.argv[1])).get("measured", True)).lower())' "$src/case.json")"
  if [ "$measured" != "true" ]; then
    echo "copied $case_name (not measured: manifest only)"
    continue
  fi
  if [ $built -eq 0 ]; then build_cobtupdt; built=1; fi
  db="golden_$(echo "$case_name" | tr -c 'a-z0-9\n' '_')"
  fresh_db "$db"
  for seed in "$dest"/inputs/*.sql; do psql -d "$db" -qX -v ON_ERROR_STOP=1 -f "$seed"; done
  set +e
  (
    cd "$dest/inputs"
    DSNRUN_DB="$db@$PGHOST:$PGPORT" DSNRUN_USER="$PGUSER" DSNRUN_PASS="$PGPASSWORD" \
    DSNRUN_PROGRAM=COBTUPDT INPFILE="$dest/inputs/INPFILE.DAT" \
    COB_PRE_LOAD=libocesql COB_LIBRARY_PATH="$OCESQL_HOME/lib" LD_LIBRARY_PATH="$OCESQL_HOME/lib" \
      "$BUILD/cobtupdt" >"$dest/SYSOUT.txt" 2>"$BUILD/$case_name.stderr"
  )
  rc=$?
  set -e
  echo "$rc" >"$dest/RETURN_CODE.txt"
  psql -d "$db" -qXAt -F'|' \
    -c "SELECT tr_type, tr_description FROM carddemo.transaction_type ORDER BY tr_type" \
    >"$dest/TRANSACTION_TYPE.txt"
  if [ -s "$BUILD/$case_name.stderr" ]; then
    echo "WARN $case_name stderr:"; cat "$BUILD/$case_name.stderr"
  fi
  psql -d "$PGADMIN_DB" -qXc "DROP DATABASE $db" >/dev/null
  chmod -R a-w "$dest"
  echo "captured $case_name (rc=$rc)"
done

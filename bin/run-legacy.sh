#!/usr/bin/env bash
# Golden command (parity.goldenCommand). Runs the legacy COBOL off-mainframe and writes golden/<case>/.
#
# For every case in modernization/parity/cases/ it copies the manifest and inputs to golden/<case>/inputs/.
# Measured batch cases of COBTUPDT (job MNTTRDB2) then run the unmodified legacy program, compiled with
# GnuCOBOL (-std=ibm) after Open-COBOL-ESQL precompilation, against a throwaway PostgreSQL database that
# stands in for Db2 (harness/legacy/db2-schema.sql plus the case's seed.sql). harness/legacy/DSNRUN.cbl
# plays "DSN RUN": it connects, calls the program and commits at normal end; OCDB_PG_IGNORE_ERROR=Y gives
# Db2's statement-level rollback. Outputs:
#   SYSTSPRT.txt          the program's DISPLAY output (TSO batch prints DISPLAY on SYSTSPRT)
#   TRANSACTION_TYPE.dat  the table after the run, ordered by TR_TYPE: TR-TYPE X(2), length 9(2), TEXT X(50)
#   RETURN-CODE.txt       the program's return code
# Needs: cobc, ocesql (and its sqlca.cbl in $OCESQL_COPY), psql/createdb with a local PostgreSQL.
set -euo pipefail
cd "$(dirname "$0")/.."

GOLDEN=${GOLDEN_PATH:-golden}
CASES=modernization/parity/cases
BUILD=${LEGACY_BUILD:-build/legacy}
OCESQL_COPY=${OCESQL_COPY:-/usr/local/share/open-cobol-esql/copy}
DB2_DCL=app/app-transaction-type-db2/dcl

build() {
  rm -rf "$BUILD" && mkdir -p "$BUILD"
  cp app/app-transaction-type-db2/cbl/COBTUPDT.cbl harness/legacy/DSNRUN.cbl harness/legacy/dsnexit.c "$BUILD/"
  # Open-COBOL-ESQL resolves EXEC SQL INCLUDE by bare member name and rejects EXEC SQL DECLARE TABLE,
  # which Db2 uses for precompile checks only; the build copy turns that statement into comments.
  python3 - "$DB2_DCL/DCLTRTYP.dcl" "$BUILD/DCLTRTYP" <<'PY'
import re, sys
src = open(sys.argv[1]).read().split("\n")
out, inside = [], False
for line in src:
    if re.search(r"EXEC SQL DECLARE .* TABLE", line):
        inside = True
    out.append(line[:6] + "*" + line[7:] if inside else line)
    if inside and "END-EXEC" in line:
        inside = False
open(sys.argv[2], "w").write("\n".join(out))
PY
  (
    cd "$BUILD"
    ocesql COBTUPDT.cbl COBTUPDT.cob >ocesql-COBTUPDT.log
    ocesql DSNRUN.cbl DSNRUN.cob >ocesql-DSNRUN.log
    cobc -c -std=ibm -I"$OCESQL_COPY" -o COBTUPDT.o COBTUPDT.cob
    cobc -x -I"$OCESQL_COPY" -o dsnrun DSNRUN.cob COBTUPDT.o dsnexit.c -locesql -lm
  )
}

manifest() { python3 -c 'import json,sys; m=json.load(open(sys.argv[1])); print(eval(sys.argv[2]))' "$1" "$2"; }

run_cobtupdt() {
  local case_dir=$1 out=$2 db="golden_$$_$RANDOM" rc
  createdb "$db"
  psql -X -q -v ON_ERROR_STOP=1 -d "$db" -f harness/legacy/db2-schema.sql
  psql -X -q -v ON_ERROR_STOP=1 -d "$db" -f "$case_dir/inputs/seed.sql"
  set +e
  DSN_DBNAME="$db" DSN_USER="${PGUSER:-$USER}" DSN_PROGRAM=COBTUPDT OCDB_PG_IGNORE_ERROR=Y \
    DD_INPFILE="$case_dir/inputs/INPFILE.dat" \
    timeout 60 "$BUILD/dsnrun" >"$out/SYSTSPRT.txt" 2>"$BUILD/$(basename "$case_dir").stderr"
  rc=$?
  set -e
  if [ "$rc" -eq 124 ]; then echo "  $(basename "$case_dir"): timed out" >&2; dropdb --force "$db"; return 1; fi
  echo "$rc" >"$out/RETURN-CODE.txt"
  # Row order is the harness's (byte order of the key), not the program's; CHAR keys are re-padded
  # because PostgreSQL drops their trailing blanks when concatenating.
  psql -X -q -A -t -d "$db" -c "SELECT rpad(tr_type::text, 2) || lpad(length(tr_description)::text, 2, '0') || rpad(tr_description, 50)
                                  FROM carddemo.transaction_type ORDER BY tr_type COLLATE \"C\"" >"$out/TRANSACTION_TYPE.dat"
  dropdb --force "$db"
}

build
mkdir -p "$GOLDEN"
for src in "$CASES"/*/; do
  name=$(basename "$src")
  dest="$GOLDEN/$name"
  rm -rf "$dest" && mkdir -p "$dest/inputs"
  cp -p "$src"* "$dest/inputs/"
  if [ "$(manifest "$src/case.json" 'm.get("measured", True)')" != "True" ]; then
    echo "  $name: not measured ($(manifest "$src/case.json" 'm["reason"][:70]')...)"
    continue
  fi
  programs=$(manifest "$src/case.json" '",".join(m["programs"])')
  case "$programs" in
    COBTUPDT) run_cobtupdt "$dest" "$dest" ;;
    *) echo "  $name: no legacy runner for $programs" >&2; exit 2 ;;
  esac
  echo "  $name: RC=$(cat "$dest/RETURN-CODE.txt"), $(wc -l <"$dest/TRANSACTION_TYPE.dat") rows"
done

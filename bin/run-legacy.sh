#!/usr/bin/env bash
# Produce golden outputs by running the legacy COBOL off-mainframe with GnuCOBOL.
# Only cases marked runnable in modernization/parity/<scope>/cases.json are run; every other
# case is reported as NOT MEASURED. Golden outputs are never derived from the migrated Java.
#
# Compile options (documented for every run): cobc -std=ibm with the copybook folders below.
# The export has no CBL/PROCESS cards, so TRUNC/ARITH/NUMPROC are GnuCOBOL -std=ibm defaults.
#
# Recipe mnttrdb2-ocesql (job MNTTRDB2, program COBTUPDT, EXEC SQL against Db2):
#   - the unmodified COBTUPDT.cbl is precompiled with Open-COBOL-ESQL (ocesql) and run against
#     PostgreSQL 16 in a scratch database built from the legacy DDL (TRNTYPE.ddl) and the case's
#     legacy seed files (ctl/*.ctl), both run unmodified;
#   - bin/legacy/DSNRUN.cbl stands in for IKJEFT01 "DSN SYSTEM(DAZ1) / RUN PROGRAM(COBTUPDT)": it
#     connects, then CALLs COBTUPDT;
#   - the DCLGEN DCLTRTYP is used with its EXEC SQL DECLARE TABLE block commented out (ocesql cannot
#     parse DECLARE TABLE; in Db2 it is a precompile-time check with no run-time effect). The host
#     variable layout is unchanged. The legacy tree is never written: sources are copied to a work dir;
#   - INPFILE is written as fixed 53-byte records (RECORDING MODE F, no line ends); program DISPLAY
#     output goes to SYSTSPRT.txt and the step return code to RETURN-CODE.txt.
#   Known precompiler deviations (cases that hit them stay NOT MEASURED, see cases.json): SQLCODE 0
#   instead of +100 for zero-row UPDATE/DELETE; non-Db2 negative SQLCODEs; whole-transaction abort.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
SCOPE="${1:-poc}"
MANIFEST="modernization/parity/$SCOPE/cases.json"
EVIDENCE="modernization/parity/$SCOPE/evidence"
LEGACY_DB="${LEGACY_DB:-carddemo_legacy}"
COBC_OPTS=(-std=ibm -I app/cpy -I app/cpy-bms
           -I app/app-transaction-type-db2/cpy -I app/app-transaction-type-db2/cpy-bms
           -I app/app-transaction-type-db2/dcl)
T=app/app-transaction-type-db2

command -v cobc >/dev/null || { echo "ERROR: cobc (GnuCOBOL) not found" >&2; exit 1; }
[ -f "$MANIFEST" ] || { echo "ERROR: $MANIFEST not found" >&2; exit 1; }
mkdir -p golden "$EVIDENCE"
echo "==> $(cobc --version | head -1); options: ${COBC_OPTS[*]}"

echo "==> Compile probe of the scope's programs (syntax only; logs in $EVIDENCE)"
for src in $(python3 -c "import json;c=json.load(open('modernization/scopes/$SCOPE/closure.json'));print(' '.join(p['file'] for p in c['programs']['owned']))"); do
  pgm="$(basename "${src%.*}")"
  if cobc "${COBC_OPTS[@]}" -fsyntax-only "$src" >"$EVIDENCE/cobc-$pgm.log" 2>&1; then
    echo "    $pgm: compiles"
  else
    echo "    $pgm: does not compile off-mainframe without a precompiler ($(head -1 "$EVIDENCE/cobc-$pgm.log" | cut -c1-90))"
  fi
done

WORK=""
build_mnttrdb2() {
  [ -n "$WORK" ] && return 0
  command -v ocesql >/dev/null || { echo "ERROR: ocesql (Open-COBOL-ESQL) not found" >&2; exit 1; }
  WORK="$(mktemp -d)"
  cp "$T/cbl/COBTUPDT.cbl" bin/legacy/DSNRUN.cbl "$WORK/"
  cp "$(dirname "$(command -v ocesql)")/../share/open-cobol-esql/copy/sqlca.cbl" "$WORK/" 2>/dev/null \
    || cp /tmp/ocesql/copy/sqlca.cbl "$WORK/"
  awk '/EXEC SQL DECLARE/{s=1} s{print "      *" substr($0,8); if(/END-EXEC/) s=0; next} {print}' \
    "$T/dcl/DCLTRTYP.dcl" > "$WORK/DCLTRTYP"
  cmp -s "$T/cbl/COBTUPDT.cbl" "$WORK/COBTUPDT.cbl" || { echo "ERROR: COBTUPDT copy differs" >&2; exit 1; }
  ( cd "$WORK" && ocesql -q COBTUPDT.cbl COBTUPDT.cob >ocesql-COBTUPDT.log && ocesql -q DSNRUN.cbl DSNRUN.cob >ocesql-DSNRUN.log \
    && cobc -std=ibm -x -o mnttrdb2 DSNRUN.cob COBTUPDT.cob -I . -L/usr/local/lib -locesql ) >"$EVIDENCE/build-mnttrdb2.log" 2>&1 \
    || { echo "ERROR: MNTTRDB2 build failed, see $EVIDENCE/build-mnttrdb2.log" >&2; exit 1; }
  {
    echo "$(cobc --version | head -1); $(ocesql --version 2>&1 | sed -n 2p); $(psql --version)"
    echo "sha256 COBTUPDT.cbl $(sha256sum "$T/cbl/COBTUPDT.cbl" | cut -c1-64) (unmodified)"
    echo "sha256 DCLTRTYP.dcl $(sha256sum "$T/dcl/DCLTRTYP.dcl" | cut -c1-64); DECLARE TABLE commented out:"
    diff "$T/dcl/DCLTRTYP.dcl" "$WORK/DCLTRTYP" || true
    echo "cobc -std=ibm -x DSNRUN.cob COBTUPDT.cob -locesql"
  } > "$EVIDENCE/mnttrdb2-build.txt"
}

run_mnttrdb2() {
  local name="$1" dir="golden/$1"
  build_mnttrdb2
  dropdb --if-exists "$LEGACY_DB" && createdb "$LEGACY_DB"
  psql -q -v ON_ERROR_STOP=1 -d "$LEGACY_DB" -c "CREATE SCHEMA carddemo" -f "$T/ddl/TRNTYPE.ddl" -f bin/legacy/sysdummy1.sql
  for s in $(python3 -c "import json,sys;[print(s) for c in json.load(open('$MANIFEST'))['cases'] if c['name']=='$name' for s in c['seed']]"); do
    psql -q -v ON_ERROR_STOP=1 -d "$LEGACY_DB" -f "$s"
  done
  rm -rf "$dir"; mkdir -p "$dir/inputs"
  python3 - "$MANIFEST" "$name" "$dir/inputs" <<'PY'
import json, sys
m, name, out = sys.argv[1:]
c = next(c for c in json.load(open(m))["cases"] if c["name"] == name)
recs = c["records"]
assert all(len(r) <= 53 for r in recs), "record longer than 53 bytes"
open(f"{out}/INPFILE", "wb").write(b"".join(r.ljust(53).encode("latin-1") for r in recs))
json.dump({"args": c["args"], "seed": c["seed"], "recipe": c["recipe"]}, open(f"{out}/case.json", "w"), indent=1)
PY
  set +e
  ( cd "$WORK" && COB_LIBRARY_PATH=/usr/local/lib COB_PRE_LOAD=libocesql LEGACY_DB="$LEGACY_DB" LEGACY_DB_USER="$(id -un)" \
      DD_INPFILE="$ROOT/$dir/inputs/INPFILE" timeout 60 ./mnttrdb2 ) >"$dir/SYSTSPRT.txt" 2>"$EVIDENCE/$name.stderr"
  rc=$?
  set -e
  [ -s "$EVIDENCE/$name.stderr" ] && { echo "ERROR: $name wrote to stderr, see $EVIDENCE/$name.stderr" >&2; exit 1; }
  [ "$rc" -eq 124 ] && { echo "ERROR: $name timed out" >&2; exit 1; }
  rm -f "$EVIDENCE/$name.stderr"
  echo "$rc" > "$dir/RETURN-CODE.txt"
  echo "    GOLDEN        $name  (rc=$rc, $(wc -l < "$dir/SYSTSPRT.txt") lines)"
}

measured=0; not_measured=0
while IFS=$'\t' read -r name runnable recipe needs; do
  if [ "$runnable" = "True" ]; then
    case "$recipe" in
      mnttrdb2-ocesql) run_mnttrdb2 "$name" ;;
      *) echo "ERROR: case $name is runnable but has no recipe '$recipe'" >&2; exit 1 ;;
    esac
    measured=$((measured + 1))
  else
    echo "    NOT MEASURED  $name  (needs: $needs)"
    not_measured=$((not_measured + 1))
  fi
done < <(python3 -c "
import json
for c in json.load(open('$MANIFEST'))['cases']:
    print(c['name'], c['runnable'], c.get('recipe', '-'), '; '.join(c['needs']) or '-', sep='\t')")
[ -n "$WORK" ] && rm -rf "$WORK"
echo "==> golden cases written: $measured; not measured: $not_measured"

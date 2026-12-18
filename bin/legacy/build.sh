#!/usr/bin/env bash
# Builds the unmodified legacy COBTUPDT with Open-COBOL-ESQL (ocesql) and
# GnuCOBOL into $1 (default build/legacy). Legacy sources are copied, never
# edited; the copy is checked against the committed blob before use.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="${1:-$ROOT/build/legacy}"
SRC="app/app-transaction-type-db2"
mkdir -p "$OUT"

copy_checked() {  # <repo path> <dest>
  cp "$ROOT/$1" "$2"
  local want got
  want="$(git -C "$ROOT" rev-parse "HEAD:$1")"
  got="$(git hash-object "$2")"
  [ "$want" = "$got" ] || { echo "build.sh: $1 differs from HEAD" >&2; exit 2; }
}

copy_checked "$SRC/cbl/COBTUPDT.cbl" "$OUT/COBTUPDT.cbl"
copy_checked "$SRC/dcl/DCLTRTYP.dcl" "$OUT/DCLTRTYP.dcl"
# ocesql 1.4 rejects the declarative EXEC SQL DECLARE ... TABLE (no runtime
# effect in Db2); the harness copy of the DCLGEN comments it out.
awk '/EXEC SQL DECLARE/{f=1} f{print "      *" substr($0,8); if(/END-EXEC/)f=0; next} {print}' \
  "$OUT/DCLTRTYP.dcl" > "$OUT/DCLTRTYP"
cp "$ROOT/bin/legacy/DSNRUN.cbl" "$ROOT/bin/legacy/DSNCOMIT.cbl" "$OUT/"

cd "$OUT"
ocesql -q --inc="$OUT" COBTUPDT.cbl COBTUPDT.cob >ocesql-COBTUPDT.log 2>&1 || { cat ocesql-COBTUPDT.log >&2; exit 3; }
for p in DSNRUN DSNCOMIT; do
  ocesql -q "$p.cbl" "$p.cob" >"ocesql-$p.log" 2>&1 || { cat "ocesql-$p.log" >&2; exit 3; }
done
COPY="${OCESQL_COPY:-/usr/local/share/open-cobol-esql/copy}"
cobc -x -std=ibm -fstatic-call -I "$COPY" -o dsnrun DSNRUN.cob COBTUPDT.cob DSNCOMIT.cob -locesql
echo "built $OUT/dsnrun"

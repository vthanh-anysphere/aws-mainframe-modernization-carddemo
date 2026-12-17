#!/usr/bin/env bash
# Produce golden outputs by running the legacy COBOL off-mainframe with GnuCOBOL.
# Only cases marked runnable in modernization/parity/<scope>/cases.json are run; every other
# case is reported as NOT MEASURED. Golden outputs are never derived from the migrated Java.
#
# Compile options (documented for every run): cobc -std=ibm with the copybook folders below.
# The export has no CBL/PROCESS cards, so TRUNC/ARITH/NUMPROC are GnuCOBOL -std=ibm defaults.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
SCOPE="${1:-poc}"
MANIFEST="modernization/parity/$SCOPE/cases.json"
EVIDENCE="modernization/parity/$SCOPE/evidence"
COBC_OPTS=(-std=ibm -I app/cpy -I app/cpy-bms
           -I app/app-transaction-type-db2/cpy -I app/app-transaction-type-db2/cpy-bms
           -I app/app-transaction-type-db2/dcl)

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
    echo "    $pgm: does not compile off-mainframe ($(head -1 "$EVIDENCE/cobc-$pgm.log" | cut -c1-110))"
  fi
done

measured=0; not_measured=0
while IFS=$'\t' read -r name runnable needs; do
  if [ "$runnable" = "True" ]; then
    echo "ERROR: case $name is marked runnable but this script has no recipe for it yet" >&2; exit 1
  else
    echo "    NOT MEASURED  $name  (needs: $needs)"
    not_measured=$((not_measured + 1))
  fi
done < <(python3 -c "
import json
for c in json.load(open('$MANIFEST'))['cases']:
    print(c['name'], c['runnable'], '; '.join(c['needs']), sep='\t')")
echo "==> golden cases written: $measured; not measured: $not_measured"

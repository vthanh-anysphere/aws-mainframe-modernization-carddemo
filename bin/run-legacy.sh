#!/usr/bin/env bash
# parity.goldenCommand: runs the legacy COBTUPDT (job MNTTRDB2 STEP1) for each
# parity case in modernization/parity/cases/ and writes golden/<case>/.
#   golden/<case>/inputs/       case.json and input files, copied byte for byte
#   golden/<case>/SYSTSPRT.txt  DISPLAY output of the step
#   golden/<case>/RETURN-CODE.txt  the step return code
#   golden/<case>/TRANSACTION_TYPE.txt  committed table after the step
# Not-measured cases get their inputs/ only. Usage: bin/run-legacy.sh [glob]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CASES="$ROOT/modernization/parity/cases"
GOLDEN="$ROOT/golden"
BUILD="$ROOT/build/legacy"
GLOB="${1:-*}"
DB="${LEGACY_DB:-carddemo_legacy}"
export LANG=C LC_ALL=C TZ=UTC

"$ROOT/bin/legacy/build.sh" "$BUILD" >/dev/null 2>"$BUILD.log" || { cat "$BUILD.log" >&2; exit 3; }

n=0
for dir in "$CASES"/$GLOB/; do
  [ -f "$dir/case.json" ] || continue
  case="$(basename "$dir")"
  out="$GOLDEN/$case"
  rm -rf "$out"; mkdir -p "$out/inputs"
  cp "$dir"/* "$out/inputs/"
  measured="$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1])).get("measured",True))' "$dir/case.json")"
  n=$((n+1))
  if [ "$measured" != "True" ]; then echo "$case: not measured (inputs only)"; continue; fi
  mapfile -t seeds < <(python3 -c 'import json,sys
for i in json.load(open(sys.argv[1]))["inputs"]:
    if i["format"]=="sql": print(sys.argv[2]+"/"+i["file"])' "$dir/case.json" "$out/inputs")
  "$ROOT/bin/legacy/db-setup.sh" "$DB" "${seeds[@]}"
  rc=0
  DD_INPFILE="$out/inputs/INPFILE.dat" DSNRUN_DB="$DB" DSNRUN_USER="$(id -un)" \
    "$BUILD/dsnrun" >"$out/SYSTSPRT.txt" 2>"$BUILD/$case.stderr" || rc=$?
  if [ -s "$BUILD/$case.stderr" ]; then
    echo "$case: unexpected stderr from the legacy run:" >&2; cat "$BUILD/$case.stderr" >&2; exit 4
  fi
  echo "$rc" >"$out/RETURN-CODE.txt"
  "$ROOT/bin/dump-transaction-type.sh" "$DB" >"$out/TRANSACTION_TYPE.txt"
  echo "$case: rc=$rc, $(wc -l <"$out/SYSTSPRT.txt") SYSTSPRT lines, $(wc -l <"$out/TRANSACTION_TYPE.txt") table rows"
done
dropdb --if-exists "$DB" >/dev/null 2>&1 || true
echo "run-legacy: $n cases"

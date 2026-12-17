#!/usr/bin/env bash
# Run the migrated Java on the same inputs as each golden case, writing migrated-out/<case>/.
# Contract per case: golden/<case>/case.json {"args": [...]} and inputs in golden/<case>/inputs/.
# The jar receives: <args> --input golden/<case>/inputs --output migrated-out/<case>
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
mkdir -p migrated-out

shopt -s nullglob
cases=(golden/*/case.json)
if [ ${#cases[@]} -eq 0 ]; then
  echo "==> no golden cases under golden/; nothing to run (see modernization/parity/*/HARNESS.md)"
  exit 0
fi

jar="$(ls migrated/target/*.jar 2>/dev/null | grep -v original | head -1 || true)"
if [ -z "$jar" ]; then
  mvn -q -B -f migrated/pom.xml -DskipTests package
  jar="$(ls migrated/target/*.jar | grep -v original | head -1)"
fi

for manifest in "${cases[@]}"; do
  dir="$(dirname "$manifest")"; name="$(basename "$dir")"
  mapfile -t args < <(python3 -c "import json,sys;[print(a) for a in json.load(open(sys.argv[1]))['args']]" "$manifest")
  rm -rf "migrated-out/$name"; mkdir -p "migrated-out/$name"
  echo "==> $name"
  java -jar "$jar" "${args[@]}" --input "$dir/inputs" --output "migrated-out/$name"
done

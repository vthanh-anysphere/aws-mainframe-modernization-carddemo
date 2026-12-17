#!/usr/bin/env bash
# Run the migrated Java on the same inputs as each golden case, writing migrated-out/<case>/.
# Contract per case: golden/<case>/inputs/case.json {"args": [...], "seed": [...]} and the case's
# input files in golden/<case>/inputs/ (case.json lives there so parity.py, which compares every
# top-level file of a golden case, does not treat it as an output).
# The jar receives: <args> --input=golden/<case>/inputs --output=migrated-out/<case>
#
# Each case starts from a fresh PostgreSQL database ($PARITY_DB, default carddemo_parity): Flyway
# creates the schema, then the case's legacy seed files run unmodified through updatable views that
# map the Db2 names (CARDDEMO.TRANSACTION_TYPE, SYSIBM.SYSDUMMY1) onto the migrated tables.
# Connection: SPRING_DATASOURCE_URL / _USERNAME from the environment; no credentials in this file.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
PARITY_DB="${PARITY_DB:-carddemo_parity}"
export SPRING_DATASOURCE_URL="${SPRING_DATASOURCE_URL:-jdbc:postgresql://127.0.0.1:5432/$PARITY_DB}"
export SPRING_DATASOURCE_USERNAME="${SPRING_DATASOURCE_USERNAME:-$(id -un)}"
mkdir -p migrated-out

shopt -s nullglob
cases=(golden/*/inputs/case.json)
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
  inputs="$(dirname "$manifest")"; dir="$(dirname "$inputs")"; name="$(basename "$dir")"
  mapfile -t args < <(python3 -c "import json,sys;[print(a) for a in json.load(open(sys.argv[1]))['args']]" "$manifest")
  mapfile -t seeds < <(python3 -c "import json,sys;[print(s) for s in json.load(open(sys.argv[1])).get('seed', [])]" "$manifest")
  echo "==> $name"
  dropdb --if-exists "$PARITY_DB" && createdb "$PARITY_DB"
  java -jar "$jar" --spring.main.web-application-type=none >/dev/null
  psql -q -v ON_ERROR_STOP=1 -d "$PARITY_DB" -f bin/legacy/sysdummy1.sql -c "
    CREATE SCHEMA carddemo;
    CREATE VIEW carddemo.transaction_type AS SELECT tr_type, tr_description FROM public.transaction_type;
    CREATE VIEW carddemo.transaction_type_category AS
      SELECT trc_type_code, trc_type_category, trc_cat_data FROM public.transaction_type_category;"
  for s in "${seeds[@]}"; do psql -q -v ON_ERROR_STOP=1 -d "$PARITY_DB" -f "$s"; done
  rm -rf "migrated-out/$name"; mkdir -p "migrated-out/$name"
  java -jar "$jar" "${args[@]}" "--input=$inputs" "--output=migrated-out/$name"
done

#!/usr/bin/env bash
# Migrated command (parity.actualCommand): runs the migrated Java on every measured parity case
# and writes migrated-out/<case>/ with the file names listed in the case's outputs.
#
# Follows the parity-case/v1 contract: reads golden/<case>/inputs/case.json and the inputs beside
# it (INPFILE.DAT is fixed 53-byte records, no newlines), skips cases with "measured": false.
# Each case gets a fresh PostgreSQL database migrated by Flyway (V1-V3) when the job starts.
#
# Usage: bin/run-migrated.sh [case-glob]   (default: poc-*)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
GOLDEN="$ROOT/golden"
OUT="$ROOT/migrated-out"
GLOB="${1:-poc-*}"
JAR="$ROOT/migrated/target/carddemo-migrated.jar"
PGHOST="${PGHOST:-localhost}" PGPORT="${PGPORT:-5432}"
PGUSER="${PGUSER:-carddemo}" PGPASSWORD="${PGPASSWORD:-carddemo}"
PGADMIN_DB="${PGADMIN_DB:-postgres}"
PGOPTIONS="${PGOPTIONS:--c client_min_messages=warning}"
export PGHOST PGPORT PGUSER PGPASSWORD PGOPTIONS

if [ ! -f "$JAR" ] || [ -n "$(find "$ROOT/migrated/src" "$ROOT/migrated/pom.xml" -newer "$JAR" -print -quit)" ]; then
  mvn -q -B -f "$ROOT/migrated/pom.xml" package >/dev/null
fi

shopt -s nullglob
for dir in "$GOLDEN"/$GLOB/; do
  case_name="$(basename "$dir")"
  manifest="$dir/inputs/case.json"
  [ -f "$manifest" ] || { echo "skip $case_name: no inputs/case.json"; continue; }
  read -r measured programs job < <(python3 - "$manifest" <<'EOF'
import json, sys
m = json.load(open(sys.argv[1]))
print(str(m.get("measured", True)).lower(), ",".join(m["programs"]), (m.get("entry") or {}).get("job") or "-")
EOF
)
  if [ "$measured" != "true" ]; then
    echo "skip $case_name: not measured"
    continue
  fi
  if [ "$programs" != "COBTUPDT" ] || [ "$job" != "MNTTRDB2" ]; then
    echo "skip $case_name: no migrated entry point for $programs / $job"
    continue
  fi

  rm -rf "$OUT/$case_name"
  mkdir -p "$OUT/$case_name"
  db="migrated_$(echo "$case_name" | tr -c 'a-z0-9\n' '_')"
  psql -d "$PGADMIN_DB" -qXc "DROP DATABASE IF EXISTS $db" -c "CREATE DATABASE $db" >/dev/null
  for seed in "$dir"/inputs/*.sql; do psql -d "$db" -qX -v ON_ERROR_STOP=1 -f "$seed"; done

  set +e
  SPRING_DATASOURCE_URL="jdbc:postgresql://$PGHOST:$PGPORT/$db" \
  SPRING_DATASOURCE_USERNAME="$PGUSER" SPRING_DATASOURCE_PASSWORD="$PGPASSWORD" \
    java -jar "$JAR" --job=MNTTRDB2 \
      --INPFILE="$dir/inputs/INPFILE.DAT" --SYSOUT="$OUT/$case_name/SYSOUT.txt" \
      >"$OUT/$case_name.log" 2>&1
  rc=$?
  set -e
  echo "$rc" >"$OUT/$case_name/RETURN_CODE.txt"
  psql -d "$db" -qXAt -F'|' \
    -c "SELECT tr_type, tr_description FROM transaction_type ORDER BY tr_type" \
    >"$OUT/$case_name/TRANSACTION_TYPE.txt"
  psql -d "$PGADMIN_DB" -qXc "DROP DATABASE $db" >/dev/null
  if [ -s "$OUT/$case_name.log" ]; then echo "note $case_name: see migrated-out/$case_name.log"; else rm -f "$OUT/$case_name.log"; fi
  echo "ran $case_name (rc=$rc)"
done

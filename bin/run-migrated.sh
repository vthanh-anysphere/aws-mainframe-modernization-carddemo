#!/usr/bin/env bash
# Actual command (parity.actualCommand). Runs the migrated Java on every measured case's inputs
# (the copies under golden/<case>/inputs/) and writes migrated-out/<case>/ with the same files as the
# golden command: SYSTSPRT.txt, TRANSACTION_TYPE.dat and RETURN-CODE.txt. The JVM's console output goes to
# migrated-out/<case>.log, next to the case directory, not into it.
# Each case gets a throwaway PostgreSQL database built by the migrated Flyway scripts plus the case's
# seed.sql; the table dump uses the same query as bin/run-legacy.sh.
set -euo pipefail
cd "$(dirname "$0")/.."

GOLDEN=${GOLDEN_PATH:-golden}
ACTUAL=${ACTUAL_PATH:-migrated-out}
JAR=migrated/target/migrated-system-0.1.0-SNAPSHOT.jar

[ -f "$JAR" ] || (cd migrated && mvn -q -B -DskipTests package)

manifest() { python3 -c 'import json,sys; m=json.load(open(sys.argv[1])); print(eval(sys.argv[2]))' "$1" "$2"; }

run_cobtupdt() {
  local inputs=$1 out=$2 db="migrated_$$_$RANDOM" rc
  createdb "$db"
  # The Flyway scripts are schema-neutral; the case seeds name the Db2 schema CARDDEMO.
  psql -X -q -v ON_ERROR_STOP=1 -d "$db" -c "CREATE SCHEMA carddemo"
  for f in migrated/src/main/resources/db/migration/V*__*.sql; do
    PGOPTIONS="-c search_path=carddemo" psql -X -q -v ON_ERROR_STOP=1 -d "$db" -f "$f"
  done
  psql -X -q -v ON_ERROR_STOP=1 -d "$db" -f "$inputs/seed.sql"
  set +e
  timeout 120 java -jar "$JAR" --spring.main.web-application-type=none --logging.level.root=WARN \
    --job=transaction-type-maintenance --input="$inputs/INPFILE.dat" --systsprt="$out/SYSTSPRT.txt" \
    --jdbc-url="jdbc:postgresql://localhost/$db?user=${PGUSER:-$USER}&currentSchema=carddemo" >"$out.log" 2>&1
  rc=$?
  set -e
  echo "$rc" >"$out/RETURN-CODE.txt"
  psql -X -q -A -t -d "$db" -c "SELECT rpad(tr_type::text, 2) || lpad(length(tr_description)::text, 2, '0') || rpad(tr_description, 50)
                                  FROM carddemo.transaction_type ORDER BY tr_type COLLATE \"C\"" >"$out/TRANSACTION_TYPE.dat"
  dropdb --force "$db"
}

mkdir -p "$ACTUAL"
for case_dir in "$GOLDEN"/*/; do
  name=$(basename "$case_dir")
  m="$case_dir/inputs/case.json"
  [ -f "$m" ] || continue
  [ "$(manifest "$m" 'm.get("measured", True)')" = "True" ] || continue
  out="$ACTUAL/$name"
  rm -rf "$out" && mkdir -p "$out"
  case "$(manifest "$m" '",".join(m["programs"])')" in
    COBTUPDT) run_cobtupdt "$case_dir/inputs" "$out" ;;
    *) echo "  $name: no migrated runner" >&2 ;;
  esac
done

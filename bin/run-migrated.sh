#!/usr/bin/env bash
# Actual command (parity.actualCommand). Runs the migrated Java on every measured case's inputs
# (the copies under golden/<case>/inputs/) and writes migrated-out/<case>/ with the same files as the
# golden command: SYSTSPRT.txt, TRANSACTION_TYPE.dat and RETURN-CODE.txt.
# Each case gets a throwaway PostgreSQL database built by the migrated Flyway scripts plus the case's
# seed.sql; the table dump uses the same query as bin/run-legacy.sh.
set -euo pipefail
cd "$(dirname "$0")/.."

GOLDEN=${GOLDEN_PATH:-golden}
ACTUAL=${ACTUAL_PATH:-migrated-out}
JAR=migrated/target/carddemo-migrated.jar

[ -f "$JAR" ] || (cd migrated && mvn -q -B -DskipTests package)

manifest() { python3 -c 'import json,sys; m=json.load(open(sys.argv[1])); print(eval(sys.argv[2]))' "$1" "$2"; }

run_cobtupdt() {
  local inputs=$1 out=$2 db="migrated_$$_$RANDOM" rc
  createdb "$db"
  for f in migrated/src/main/resources/db/migration/V*__*.sql; do
    psql -X -q -v ON_ERROR_STOP=1 -d "$db" -f "$f"
  done
  psql -X -q -v ON_ERROR_STOP=1 -d "$db" -c "SET search_path TO carddemo" -f "$inputs/seed.sql"
  set +e
  timeout 60 java -jar "$JAR" cobtupdt \
    --jdbc-url "jdbc:postgresql:///$db?user=${PGUSER:-$USER}" \
    --input "$inputs/INPFILE.dat" >"$out/SYSTSPRT.txt" 2>"$out.stderr"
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

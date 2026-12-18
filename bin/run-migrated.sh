#!/usr/bin/env bash
# parity.actualCommand: runs the migrated COBTUPDT job for each measured case of
# golden/<case>/inputs/case.json and writes migrated-out/<case>/ with the same
# output names as bin/run-legacy.sh. Not-measured cases are skipped.
# Per case: fresh PostgreSQL database, Flyway migrations (--job=db-migrate), the
# same legacy seed cards the legacy harness loads, then --job=cobtupdt.
# The database password is generated per run and passed through the environment.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
GOLDEN="$ROOT/golden"
ACTUAL="$ROOT/migrated-out"
GLOB="${1:-*}"
DB="${MIGRATED_DB:-carddemo_migrated}"
ROLE="${MIGRATED_DB_ROLE:-carddemo_migrated}"
SRC="$ROOT/app/app-transaction-type-db2"
export LANG=C LC_ALL=C TZ=UTC

mvn -q -B -f "$ROOT/migrated/pom.xml" package >"$ROOT/build/migrated-package.log" 2>&1 \
  || { tail -40 "$ROOT/build/migrated-package.log" >&2; exit 3; }
JAR="$(ls "$ROOT"/migrated/target/migrated-system-*.jar | grep -v original | head -1)"

TRANSACTIONTYPE_DB_PASSWORD="$(openssl rand -hex 24)"
export TRANSACTIONTYPE_DB_PASSWORD
psql -X -q -d postgres -v ON_ERROR_STOP=1 -v role="$ROLE" -v pw="$TRANSACTIONTYPE_DB_PASSWORD" >/dev/null <<'SQL'
SELECT format('CREATE ROLE %I LOGIN', :'role') WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'role') \gexec
SELECT format('ALTER ROLE %I PASSWORD %L', :'role', :'pw') \gexec
SQL

java_job() {
  java -jar "$JAR" --spring.main.web-application-type=none --logging.level.root=WARN \
    --transactiontype.db.url="jdbc:postgresql://127.0.0.1:5432/$DB" --transactiontype.db.user="$ROLE" "$@"
}

mkdir -p "$ACTUAL"
n=0
for dir in "$GOLDEN"/$GLOB/; do
  manifest="$dir/inputs/case.json"
  [ -f "$manifest" ] || continue
  case="$(basename "$dir")"
  measured="$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1])).get("measured",True))' "$manifest")"
  [ "$measured" = "True" ] || { echo "$case: not measured, skipped"; continue; }
  out="$ACTUAL/$case"; rm -rf "$out"; mkdir -p "$out"
  dropdb --if-exists "$DB" >/dev/null 2>&1
  createdb -T template0 -E UTF8 --locale=C -O "$ROLE" "$DB"
  java_job --job=db-migrate >"$ROOT/build/$case.migrate.log" 2>&1 || { cat "$ROOT/build/$case.migrate.log" >&2; exit 4; }
  {
    echo "\\set ON_ERROR_STOP on"
    echo "CREATE SCHEMA sysibm; CREATE TABLE sysibm.sysdummy1 (ibmreqd CHAR(1)); INSERT INTO sysibm.sysdummy1 VALUES ('Y');"
    cat "$SRC/ctl/DB2LTTYP.ctl"; echo
    cat "$SRC/ctl/DB2LTCAT.ctl"; echo
  } | psql -q -X -d "$DB" >/dev/null
  rc=0
  java_job --job=cobtupdt --inpfile="$dir/inputs/INPFILE.dat" --systsprt="$out/SYSTSPRT.txt" \
    >"$ROOT/build/$case.migrated.log" 2>&1 || rc=$?
  echo "$rc" >"$out/RETURN-CODE.txt"
  "$ROOT/bin/dump-transaction-type.sh" "$DB" >"$out/TRANSACTION_TYPE.txt"
  n=$((n+1))
  echo "$case: rc=$rc"
done
dropdb --if-exists "$DB" >/dev/null 2>&1 || true
echo "run-migrated: $n measured cases run"

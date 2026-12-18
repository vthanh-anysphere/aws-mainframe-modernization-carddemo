#!/usr/bin/env bash
# Applies every Flyway migration, in version order, to a throwaway PostgreSQL database and drops it.
# Connection comes from the standard PG* environment variables (local socket by default).
set -euo pipefail
cd "$(dirname "$0")/.."
db="migrate_check_$$"
createdb "$db"
trap 'dropdb --if-exists "$db"' EXIT
for f in $(ls migrated/src/main/resources/db/migration/V*__*.sql | sort -t V -k2 -n); do
  psql -X -q -v ON_ERROR_STOP=1 -d "$db" -f "$f"
done
echo "applied $(ls migrated/src/main/resources/db/migration/V*__*.sql | wc -l) migration(s) to $db"

#!/usr/bin/env bash
# Creates a fresh PostgreSQL database <db> standing in for Db2 subsystem DAZ1,
# from the legacy DDL and load cards of app-transaction-type-db2:
#   ddl/TRNTYPE.ddl    CARDDEMO.TRANSACTION_TYPE (run as is)
#   ddl/TRNTYCAT.ddl   CARDDEMO.TRANSACTION_TYPE_CATEGORY, FK ON DELETE RESTRICT
#   ctl/DB2LTTYP.ctl   the 7 seed types (SELECT ... FROM SYSIBM.SYSDUMMY1)
#   ctl/DB2LTCAT.ctl   the 18 seed categories (every seed type has one)
# plus optional extra SQL (a case's `sql` input) applied after the seed.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
DB="$1"; shift
SRC="$ROOT/app/app-transaction-type-db2"
dropdb --if-exists "$DB" >/dev/null 2>&1
createdb -T template0 -E UTF8 --locale=C "$DB"
{
  echo "\\set ON_ERROR_STOP on"
  echo "CREATE SCHEMA carddemo;"
  echo "CREATE SCHEMA sysibm;"
  echo "CREATE TABLE sysibm.sysdummy1 (ibmreqd CHAR(1));"
  echo "INSERT INTO sysibm.sysdummy1 VALUES ('Y');"
  cat "$SRC/ddl/TRNTYPE.ddl"; echo
  # Db2's "FOREIGN KEY <name> (<cols>)" is written as PostgreSQL's
  # "CONSTRAINT <name> FOREIGN KEY (<cols>)"; nothing else is changed.
  sed -E 's/FOREIGN KEY ([A-Z_]+) \(/CONSTRAINT \1 FOREIGN KEY (/' "$SRC/ddl/TRNTYCAT.ddl"; echo
  cat "$SRC/ctl/DB2LTTYP.ctl"; echo
  cat "$SRC/ctl/DB2LTCAT.ctl"; echo
  for extra in "$@"; do cat "$extra"; echo; done
} | psql -q -X -d "$DB" >/dev/null

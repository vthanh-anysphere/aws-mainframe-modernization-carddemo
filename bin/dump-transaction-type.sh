#!/usr/bin/env bash
# Writes the committed contents of the transaction type table in database $1
# (table $2, default carddemo.transaction_type) as one line per row:
#   TR_TYPE|TR_DESCRIPTION|OCTET_LENGTH(TR_DESCRIPTION)
# ordered by TR_TYPE in byte order. The legacy and migrated runners both use
# this file, so the dump format can't cause a parity difference by itself.
set -euo pipefail
DB="$1"; TABLE="${2:-carddemo.transaction_type}"
psql -X -A -t -q -d "$DB" -c \
  "SELECT tr_type || '|' || tr_description || '|' || octet_length(tr_description)
     FROM $TABLE ORDER BY tr_type COLLATE \"C\""

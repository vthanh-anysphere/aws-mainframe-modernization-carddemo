# Migration notes

## Shared contracts (scope shared)

- `shared.domain.Account` and `shared.adapter.record.CopybookLayouts.ACCOUNT_RECORD` follow `app/cpy/CVACT01Y.cpy`.
  The copybook's misspelt `ACCT-EXPIRAION-DATE` is kept as the field name so parity field diffs name the legacy field.
- `shared.adapter.record.CopybookLayouts.CARDDEMO_COMMAREA` follows `app/cpy/COCOM01Y.cpy` (160 bytes).
- `shared.domain.TransactionType` is the DCLTRANSACTION-TYPE host structure (`app/app-transaction-type-db2/dcl/DCLTRTYP.dcl`):
  CHAR(2) code kept as received (blanks included), VARCHAR(50) description with trailing spaces kept.
- `shared.adapter.jdbc.JdbcAccountStore` reads the `account` table of `V1__shared_account.sql`. ACCTDATA stays the
  legacy system of record for the poc (SCOPE.md decision), so nothing in the poc writes it.
- Assumption: ASCII with overpunched signs for record files, matching `app/data/ASCII/` (an EBCDIC file transferred as text).

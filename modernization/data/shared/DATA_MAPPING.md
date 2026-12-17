# Data mapping: CardDemo, foundation scope `shared`

_Phase 4. Drafts in `modernization/data/` come from `tools/map_copybooks.py`. This document records the reviewed decisions for the shared contracts the POC uses (see `modernization/scopes/shared/SCOPE.md`: the "system shared contract" copybooks no scope uses yet are deferred)._

## Stores in scope
| Legacy store | Type (Db2/VSAM KSDS/ESDS/IMS/seq) | Layout (copybook/DCLGEN/DBD) | PostgreSQL table | Primary key | Notes |
|---|---|---|---|---|---|
| AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS (CICS file ACCTDAT) | VSAM KSDS, 300-byte records, key offset 0 length 11 | `app/cpy/CVACT01Y.cpy:4-17` | `account` | `acct_id` (VSAM key ACCT-ID) | Read by poc COACCT01 (`app/app-vsam-mq/cbl/COACCT01.cbl:396`). Boundary decision: legacy-system-of-record. In the POC the table is a read copy loaded from `app/data/ASCII/acctdata.txt` for tests |

Shared copybooks used by poc programs that are not stores (record or constant contracts, no table):

| Copybook | Becomes | Notes |
|---|---|---|
| COCOM01Y | `CardDemoCommArea` record in the CICS facade | 88-levels CDEMO-USRTYP-ADMIN/USER become an enum `UserType {A, U}`; CDEMO-PGM-CONTEXT 88-levels become enum `{ENTER(0), REENTER(1)}` (`app/cpy/COCOM01Y.cpy:26-31`) |
| COTTL01Y, CSMSG01Y, CSMSG02Y, CSSTRPFY, CSSETATY, CSUTLDWY, CSDAT01Y | constants / helpers in the facade | screen titles, common messages, PF-key decoding, date work areas; no persisted data |
| CSUSR01Y, CVACT02Y, CVCRD01Y | Java records only | COPYed by poc programs but no poc store uses them; tables deferred to the scope that owns USRSEC / CARDDATA |
| DCLTRTYP | `TransactionTypeRow` host-variable record | The table it describes (DB2:TRANSACTION_TYPE) is owned by scope poc and created in poc's migration `V2__poc_transaction_type.sql`; this scope owns only the record contract |

## Field decisions requiring review
| Table.column | Legacy field / PIC | Decision | Reason | Approved by |
|---|---|---|---|---|
| account.acct_id | ACCT-ID 9(11) | BIGINT with CHECK 0..99999999999 | unsigned 11-digit zoned key; resolves the draft's "unsigned" note | |
| account.acct_curr_bal, acct_credit_limit, acct_cash_credit_limit, acct_curr_cyc_credit, acct_curr_cyc_debit | S9(10)V99 zoned | NUMERIC(12,2), BigDecimal | exact money; sign carried in the last zoned digit on file | |
| account.acct_open_date, acct_expiration_date, acct_reissue_date | X(10) | VARCHAR(10), kept as text | the files hold `YYYY-MM-DD` text but nothing in the code validates it; converting to DATE would reject or alter bad values. Reconsider when a scope that writes accounts migrates | |
| account.acct_expiration_date | ACCT-EXPIRAION-DATE X(10) | column spelled `expiration` | legacy name is misspelt; the Java record maps the legacy name | |
| account (FILLER) | FILLER X(178) | dropped | unused bytes 123-300; re-padded with spaces on any legacy write | |
| account.acct_active_status | X(01) | CHAR(1), no CHECK | no 88-levels in CVACT01Y; observed values `Y`/`N` are data, not code | |

## Conversion
- Code page: EBCDIC (IBM-037 assumed; confirm with the owner) to UTF-8. The export's `app/data/ASCII/acctdata.txt` is already ASCII.
- Packed/zoned decimal handling and sign conventions: CVACT01Y has no COMP-3 fields. Signed zoned fields use the overpunch in the last byte (`{`=+0, `A`-`I`=+1..+9, `}`=-0, `J`-`R`=-1..-9 in the ASCII export, e.g. `00000001940{` = +194.00, `app/data/ASCII/acctdata.txt:1`).
- Dates (two-digit years; windowing rule if approved): none in this layout (4-digit years as text).
- Low-values/high-values and spaces in numeric fields: rejected at load and counted as reconciliation errors; none in the 50-record export.

## Unload / load / reconcile
| Table | Unload method | Load method | Count check | Sum check (columns) | Hash check |
|---|---|---|---|---|---|
| account | IDCAMS REPRO of the KSDS to a 300-byte sequential file, transferred as binary | loader decodes zoned fields per `cvact01y.mapping.json` and inserts | 50 records in the export = 50 rows | sums of acct_curr_bal, acct_credit_limit, acct_cash_credit_limit, acct_curr_cyc_credit, acct_curr_cyc_debit | SHA-256 of the re-encoded 300-byte records equals SHA-256 of the unload |

## Flyway migrations
| Version | File | Contents |
|---|---|---|
| 1 | `migrated/src/main/resources/db/migration/V1__shared_account.sql` | `account` table |

## Assumptions
- The ACCTDATA unload has the same layout as `app/data/ASCII/acctdata.txt` (300 bytes, 50 records).
- No foreign keys from `account` until the card and customer stores migrate.

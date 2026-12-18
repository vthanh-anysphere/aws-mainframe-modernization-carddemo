# Data mapping: CardDemo, foundation scope `shared`

_Phase 4. Drafts in `modernization/data/` come from `tools/map_copybooks.py` (copybooks and Db2 DDL/DCLGEN). This document records the reviewed decisions. The phase 4 gate (`tools/data_gate.py`) checks it: every section filled and no placeholder left, every store the scope owns in "Stores in scope", and a row in "Field decisions" (`table.column` or `table.*`, with a decision and a reason) for every draft field flagged `REVIEW REQUIRED`._

Scope `shared` owns 20 copybooks and one data store (`modernization/scopes/shared/closure.json`). Only the account master is a persistent store used by the POC; the other owned copybooks are either working-storage/COMMAREA layouts (no table, Java records only) or layouts of stores no defined scope uses yet (deferred to the scope that will own the store). Decisions below are recorded by the delegate approver for this run.

## Stores in scope
| Legacy store | Type (Db2/VSAM KSDS/ESDS/IMS/seq) | Layout (copybook/DCLGEN/DBD) | PostgreSQL table | Primary key | Notes |
|---|---|---|---|---|---|
| DSN:AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS | VSAM KSDS (300-byte records, key ACCT-ID, offset 0 length 11) | CVACT01Y (`app/cpy/CVACT01Y.cpy:4`) | `account` (`V1__shared_account.sql`) | `acct_id` | Read by COACCT01 in scope poc (`app/app-vsam-mq/cbl/COACCT01.cbl:396`). Boundary decision in poc: legacy-system-of-record, so the POC reads through an adapter; the table exists for the migrated read path and the reconciliation below. 178-byte FILLER not stored. |

## Field decisions requiring review
| Table.column | Legacy field / PIC | Decision | Reason | Approved by |
|---|---|---|---|---|
| cvact01y.acct_id | ACCT-ID PIC 9(11) | `account.acct_id BIGINT` with `CHECK (0..99999999999)`; primary key | Unsigned 11-digit zoned key; negatives impossible in the source picture | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| cvact01y.* | ACCOUNT-RECORD | Table renamed `account`; misspelt ACCT-EXPIRAION-DATE becomes `acct_expiration_date`; the three X(10) dates stay `CHAR(10)` text (seed data holds `YYYY-MM-DD`, `app/data/ASCII/acctdata.txt:1`), no DATE conversion | Parity compares the source representation; date conversion would be a business decision not taken here | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| cocom01y.* | CARDDEMO-COMMAREA (COCOM01Y) | No table. Java record `CardDemoCommarea` in the facade session; unsigned ids kept as `long` with the source width; 88-levels (user type A/U, program context 0/1) become enums | CICS COMMAREA is transient conversation state, not a data store | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| csdat01y.* | WS-DATE-TIME (CSDAT01Y) | No table. Working-storage date/time scratch area; represented by `CobolDates` and `java.time` in code, no century windowing (all years are 4-digit) | Not persisted; flagged dates are current-time fields filled by FUNCTION CURRENT-DATE | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| csutldwy.* | Date-edit work area (CSUTLDWY) | No table. Date validation logic maps to `CobolDates`; REDEFINES WS-SEVERITY keeps the numeric view only | Working storage of the date-edit routine, not persisted | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| cvcrd01y.* | CARD work area (CVCRD01Y) | No table. Screen/work fields for card programs; Java record only when a card scope is defined | Working storage, not a store | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| cvact02y.* | CARD-RECORD (CVACT02Y) | Deferred: no table in this run | Its store (CARDDATA) is not used by any defined scope; the scope that owns it maps it | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| cvact03y.* | CARD-XREF-RECORD (CVACT03Y) | Deferred: no table in this run | Store CARDXREF not used by any defined scope | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| cvcus01y.* | CUSTOMER-RECORD (CVCUS01Y) | Deferred: no table in this run | Store CUSTDATA not used by any defined scope | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| cvtra05y.* | TRAN-RECORD (CVTRA05Y) | Deferred: no table in this run | Store TRANSACT not used by any defined scope | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| cipaudty.* | Pending authorization detail (IMS segment) | Deferred: no table in this run | IMS DB (partial support); authorization app is out of POC scope | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| cipausmy.* | Pending authorization summary (IMS segment) | Deferred: no table in this run | IMS DB (partial support); authorization app is out of POC scope | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |

## Conversion
- Code page: the export carries the account master as ASCII text (`app/data/ASCII/acctdata.txt`), so the reload in this run reads ASCII (ISO-8859-1 equivalent for this data) to UTF-8; the production EBCDIC code page is an open question in `modernization/readiness.md` (IBM-037 assumed by `Ebcdic` until the owner confirms).
- Packed/zoned decimal handling and sign conventions: amounts are signed zoned decimal with the sign overpunched in the last digit (`{` = +0, `A`-`I` = +1..+9, `}` = -0, `J`-`R` = -1..-9), decoded with `ZonedDecimal` (ASCII overpunch) into `BigDecimal` scale 2; never floating point.
- Dates (two-digit years; windowing rule if approved): none in this layout; the three dates are already `YYYY-MM-DD` text and stay text.
- Low-values/high-values and spaces in numeric fields: a numeric field holding spaces or low-values is rejected by `ZonedDecimal` (InvalidNumericDataException) and the record is counted as a reconciliation exception, not loaded as zero.

## Unload / load / reconcile
| Table | Unload method | Load method | Count check | Sum check (columns) | Hash check |
|---|---|---|---|---|---|
| account | IDCAMS REPRO of the KSDS to a 300-byte sequential file (as `app/jcl/ACCTFILE.jcl` loads it in reverse); in this run the export's `app/data/ASCII/acctdata.txt` | `FixedRecord` reader (CVACT01Y layout) to batched INSERT | 50 records in the export = 50 rows | sum of acct_curr_bal, acct_credit_limit, acct_cash_credit_limit, acct_curr_cyc_credit, acct_curr_cyc_debit | SHA-256 over the re-encoded 122 data bytes per record (FILLER excluded), ordered by acct_id |

## Flyway migrations
| Version | File | Contents |
|---|---|---|
| 1 | `migrated/src/main/resources/db/migration/V1__shared_account.sql` | `account` table, PK acct_id, NUMERIC(12,2) amounts, CHAR(10) dates |

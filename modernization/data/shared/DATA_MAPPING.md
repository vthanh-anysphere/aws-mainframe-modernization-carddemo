# Data mapping: CardDemo, scope `shared` (foundation)

_Phase 4, round 6. Drafts in `modernization/data/` come from `tools/map_copybooks.py`. This document records the reviewed decisions for the one data store and the shared copybooks the `shared` scope owns (`modernization/scopes/shared/closure.json`). Every decision cites the legacy source; nothing here comes from outside the repository._

## Stores in scope
| Legacy store | Type (Db2/VSAM KSDS/ESDS/IMS/seq) | Layout (copybook/DCLGEN/DBD) | PostgreSQL table | Primary key | Notes |
|---|---|---|---|---|---|
| DSN:AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS | VSAM KSDS, RECLN 300 (`app/cpy/CVACT01Y.cpy:2`) | CVACT01Y `ACCOUNT-RECORD` | `account` | `acct_id` (KSDS key, read by `RIDFLD WS-CARD-RID-ACCT-ID-X`, `app/app-vsam-mq/cbl/COACCT01.cbl:394-399`) | Boundary decision `legacy-system-of-record` (scope poc): writers outside the POC (CBACT04C, CBTRN02C, COACTUPC, COBIL00C) keep the VSAM file as the record; the table is a reconciled read copy. No foreign keys: no other store in these scopes references an account. |

The other 19 owned copybooks (COCOM01Y, COTTL01Y, CSDAT01Y, CSMSG01Y, CSMSG02Y, CSSETATY, CSSTRPFY, CSUSR01Y, CSUTLDWY, CVACT02Y, CVACT03Y, CVCRD01Y, CVCUS01Y, CVTRA05Y, CIPAUDTY, CIPAUSMY, IMSFUNCS, PAUTBPCB, DCLTRTYP) describe COMMAREAs, screen titles, messages, working-storage utilities, records of stores no POC program opens, or (DCLTRTYP) the host structure of a Db2 table the `poc` scope owns. They get Java record types in phase 6 where a program uses them and no table here. DCLTRTYP's table is mapped in `modernization/data/poc/DATA_MAPPING.md`.

## Field decisions requiring review
| Table.column | Legacy field / PIC | Decision | Reason | Approved by |
|---|---|---|---|---|
| account.acct_id | ACCT-ID PIC 9(11) (`CVACT01Y.cpy:5`) | BIGINT with CHECK 0..99999999999 | Unsigned 11-digit zoned key; the check keeps the PIC range instead of widening it | Cursor agent bc-3153da93 (round 6 run, poc and shared scopes), delegated by Vinny Thanh, repo owner |
| account.acct_open_date | ACCT-OPEN-DATE PIC X(10) (`CVACT01Y.cpy:10`) | CHAR(10) text, not DATE | Alphanumeric in the record; sample data holds `YYYY-MM-DD` (`app/data/ASCII/acctdata.txt:1`) but nothing in the POC validates it, and COACCT01 copies it to the reply as text (`COACCT01.cbl:152,408-420`). Converting would invent validation | same |
| account.acct_expiraion_date | ACCT-EXPIRAION-DATE PIC X(10) (`CVACT01Y.cpy:11`) | CHAR(10) text; legacy spelling kept in the column name | As above; the name matches the copybook for traceability | same |
| account.acct_reissue_date | ACCT-REISSUE-DATE PIC X(10) (`CVACT01Y.cpy:12`) | CHAR(10) text | As above | same |
| account.acct_addr_zip | ACCT-ADDR-ZIP PIC X(10) | CHAR(10) (draft said VARCHAR) | Fixed-width field; CHAR keeps trailing spaces for byte parity of the reply | same |
| account.acct_group_id | ACCT-GROUP-ID PIC X(10) | CHAR(10) (draft said VARCHAR) | As above | same |
| account.* | FILLER PIC X(178) (`CVACT01Y.cpy:16`) | Not stored; written back as 178 spaces on any legacy-format export | No program in scope reads it | same |
| cvact02y.* | CARD-RECORD (`app/cpy/CVACT02Y.cpy`, RECLN 150) | No table in this round; Java record type only | Layout of the card VSAM file, which no POC program opens; its table is decided when the scope that owns card maintenance migrates | same |
| cvact03y.* | CARD-XREF-RECORD (`app/cpy/CVACT03Y.cpy`, RECLN 50) | No table in this round | Card cross-reference file; no POC program opens it | same |
| cvcrd01y.* | CC-WORK-AREAS (`app/cpy/CVCRD01Y.cpy`), including the REDEFINES `CC-CARD-NUM-N`, `CC-CUST-ID-N` | Not persisted; Java working-storage type; keep the alphanumeric view as the field and derive the numeric view | Working storage of the card screens, not a record of any file or table | same |
| cvcus01y.* | CUSTOMER-RECORD (`app/cpy/CVCUS01Y.cpy`, RECLN 500) | No table in this round | Customer file; no POC program opens it | same |
| cvtra05y.* | TRAN-RECORD (`app/cpy/CVTRA05Y.cpy`, RECLN 350) | No table in this round | Transaction file; no POC program opens it | same |
| cipaudty.* | authorization detail IMS segment (`app/app-authorization-ims-db2-mq/cpy/CIPAUDTY.cpy`) | No table in this round | IMS segment of the authorization module, outside the POC; its SSAs are decoded when that module's scope runs phase 4 | same |
| cipausmy.* | authorization summary IMS segment (`CIPAUSMY.cpy`) | No table in this round | As above | same |
| cocom01y.* | CARDDEMO-COMMAREA (`app/cpy/COCOM01Y.cpy`) | Not persisted; Java COMMAREA record in phase 6 | CICS COMMAREA passed between programs, not stored | same |
| csdat01y.* | WS-DATE-TIME (`app/cpy/CSDAT01Y.cpy`) | Not persisted; Java working-storage type | Working storage for the current date and time | same |
| csutldwy.* | date-validation working storage (`app/cpy/CSUTLDWY.cpy`) | Not persisted; Java working-storage type | Working storage of the date-edit routine (used by COACTUPC, outside the POC) | same |

## Conversion
- Code page: the repository's sample data is ASCII (`app/data/ASCII/`); the production code page is open (readiness OQ-0-1). Unload converts EBCDIC (code page to be confirmed) to UTF-8 before load; all account text fields are single-byte.
- Packed/zoned decimal handling and sign conventions: every numeric field of CVACT01Y is zoned (DISPLAY), signed fields use the trailing overpunch (`{` = +0 … `I` = +9, `}` = -0 … `R` = -9; `acctdata.txt:1` shows `00000001940{`). Load through `platform.cobol.ZonedDecimal` into NUMERIC(12,2) (scale 2 from `V99`); never float or double.
- Dates (two-digit years; windowing rule if approved): none; the three dates are 10-character text with four-digit years and are kept as text. No century window is needed or invented.
- Low-values/high-values and spaces in numeric fields: the load rejects a record whose zoned field holds spaces or low-values and lists it in the reconciliation report; no silent zero.

## Unload / load / reconcile
| Table | Unload method | Load method | Count check | Sum check (columns) | Hash check |
|---|---|---|---|---|---|
| account | IDCAMS REPRO of the KSDS to a flat file (RECFM F, LRECL 300) | Java loader using `RecordLayout` for CVACT01Y into `account` | record count of the unload = row count | sum of acct_curr_bal, acct_credit_limit, acct_cash_credit_limit, acct_curr_cyc_credit, acct_curr_cyc_debit | SHA-256 of the re-rendered 300-byte records (FILLER as spaces) = SHA-256 of the unload |

## Flyway migrations
| Version | File | Contents |
|---|---|---|
| 1 | `migrated/src/main/resources/db/migration/V1__shared_account.sql` | `account` table, primary key and key range check |

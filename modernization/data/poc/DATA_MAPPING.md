# Data mapping: CardDemo, scope `poc`

_Phase 4. Maps only what `poc` owns (`modernization/scopes/poc/closure.json`): Db2 tables TRANSACTION_TYPE and TRANSACTION_TYPE_CATEGORY, the TRANEXTR unload files, and COBTUPDT's input file. ACCTDATA (read by COACCT01) belongs to `shared` (see `../shared/DATA_MAPPING.md`). MQ messages are mapped as Java records, not tables._

## Stores in scope
| Legacy store | Type (Db2/VSAM KSDS/ESDS/IMS/seq) | Layout (copybook/DCLGEN/DBD) | PostgreSQL table | Primary key | Notes |
|---|---|---|---|---|---|
| CARDDEMO.TRANSACTION_TYPE | Db2 (CCSID EBCDIC) | DDL `app/app-transaction-type-db2/ctl/DB2CREAT.ctl:35`, DCLGEN `dcl/DCLTRTYP.dcl` | `transaction_type` | `tr_type` | Unique index XTRAN_TYPE = PK. Written by COBTUPDT, COTRTLIC (update/delete), COTRTUPC (insert/update/delete) |
| CARDDEMO.TRANSACTION_TYPE_CATEGORY | Db2 (CCSID EBCDIC) | DDL `ctl/DB2CREAT.ctl:75`, `ddl/TRNTYCAT.ddl`, DCLGEN `dcl/DCLTRCAT.dcl` | `transaction_type_category` | (`trc_type_code`, `trc_type_category`) | FK to `transaction_type` **ON DELETE RESTRICT** (`ddl/TRNTYCAT.ddl`): deleting a type with categories fails (Db2 SQLCODE -532; PostgreSQL SQLSTATE 23503). Read by no program in scope; written only by the TRANEXTR unload |
| AWS.M2.CARDDEMO.TRANTYPE.PS / TRANCATG.PS (+ GDG backups) | Sequential, fixed | DSNTIAUL output of the SELECTs in `jcl/TRANEXTR.jcl:76` and following; matches CVTRA03Y (60 bytes) / CVTRA04Y (60 bytes) | none (file output) | - | `feed-legacy`: the migrated extract writes the same fixed-width layout for the legacy TRANTYPE/TRANCATG REPRO jobs |
| INPFILE (MNTTRDB2) | Sequential, fixed 53 bytes | COBTUPDT FD `WS-INPUT-VARS` (`cbl/COBTUPDT.cbl:39-46`): action X(1), code X(2), description X(50); the ASCII seed files end lines with CRLF | none (batch input) | - | Java record `TranTypeMaintRequest` |
| MQ request/reply (COACCT01, CODATE01) | IBM MQ messages | Program working storage (`app/app-vsam-mq/cbl/COACCT01.cbl:130`, `CODATE01.cbl`) | none | - | Java records; layouts in the phase 3 rules (BR-COACCT01-007/012/018, BR-CODATE01-004/009) |

## Field decisions requiring review
| Table.column | Legacy field / PIC | Decision | Reason | Approved by |
|---|---|---|---|---|
| transaction_type.tr_type | Db2 `CHAR(2)` / DCL-TR-TYPE `X(2)` | `CHAR(2) COLLATE "C"` | Programs accept only 2-digit codes (BR-COTRTUPC-004, BR-COTRTLIC-007). For digits EBCDIC and byte order agree, so `ORDER BY tr_type` returns the same sequence as Db2. A letter code inserted by COBTUPDT (no validation, BR-COBTUPDT-009) would sort differently: recorded as a parity trap | agent (delegated by repo owner, POC run) |
| transaction_type.tr_description | Db2 `VARCHAR(50)` / DCL-TR-DESCRIPTION-LEN `S9(4) COMP` + TEXT `X(50)` | `VARCHAR(50) COLLATE "C"`; the Java writes the value **blank-padded to 50** exactly as legacy does | All three writers move 50 into the length field (BR-COBTUPDT-015, BR-COTRTLIC-032, BR-COTRTUPC-009). Preserved bug-for-bug; trimming is an open question for the SME | agent (delegated by repo owner, POC run) |
| transaction_type_category.* | `CHAR(2)`, `CHAR(4)`, `VARCHAR(50)` | Same types, `COLLATE "C"`, FK `ON DELETE RESTRICT` | Carried from DDL | agent (delegated by repo owner, POC run) |
| (filter) `LIKE` on tr_description | COTRTLIC description filter (BR-COTRTLIC-009) | Case-sensitive `LIKE` with the user's `%`/`_` passed through | Db2 `LIKE` is case-sensitive; PostgreSQL `LIKE` with `COLLATE "C"` is also case-sensitive; wildcard pass-through preserved | agent (delegated by repo owner, POC run) |
| Db2 SQLCODE mapping | SQLCODE 0 / +100 / -532 / -911 / other | PostgreSQL: success / no row / SQLSTATE 23503 / 40001, 40P01, 55P03 / other | Programs branch on these codes; the Java maps SQLSTATE back to the legacy SQLCODE so message texts match | agent (delegated by repo owner, POC run) |

No REDEFINES, OCCURS, 88-level or two-digit-year fields in owned layouts (`REVIEW REQUIRED` notes in the drafts for DCLTRTYP/DCLTRCAT concern only the COMP length fields, which are not columns).

## Conversion
- Code page: Db2 CCSID EBCDIC (assumed IBM-037) to UTF-8 via the unload. The ASCII copies `app/data/ASCII/trantype.txt` and `trancatg.txt` are the seed source on this VM.
- Packed/zoned decimal handling and sign conventions: none in these tables. The 8-digit `00000000` trailer in the ASCII seed files is FILLER in CVTRA03Y/CVTRA04Y and is not carried.
- Dates (two-digit years; windowing rule if approved): none.
- Low-values/high-values and spaces in numeric fields: n/a. A blank type code is rejected at load.

## Unload / load / reconcile
| Table | Unload method | Load method | Count check | Sum check (columns) | Hash check |
|---|---|---|---|---|---|
| transaction_type | DSNTIAUL (as `jcl/TRANEXTR.jcl` STEP40) to 60-byte fixed records, binary transfer, IBM-037 to UTF-8 | `COPY transaction_type FROM` after converting fixed fields (description right-padded to 50) | Rows in = rows out | n/a (no numeric columns) | SHA-256 over `tr_type || rpad(tr_description,50)` ordered by `tr_type` |
| transaction_type_category | DSNTIAUL (TRANEXTR STEP50) | `COPY` after `transaction_type` (FK order) | Rows in = rows out; every `trc_type_code` present in `transaction_type` | n/a | SHA-256 over the three columns ordered by PK |

## Flyway migrations
| Version | File | Contents |
|---|---|---|
| 2 | `migrated/src/main/resources/db/migration/V2__poc_transaction_type.sql` | `transaction_type`, `transaction_type_category` with PKs and the RESTRICT FK (applied to PostgreSQL 16.16 on this VM; FK rejects deleting a referenced type as Db2 does) |

Seed data is not put in a Flyway migration (production schema stays data-free). Tests load `app/data/ASCII/trantype.txt` and `trancatg.txt` through a test fixture.

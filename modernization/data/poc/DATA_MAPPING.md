# Data mapping: CardDemo, scope `poc`

_Phase 4. The kit's draft tool (`tools/map_copybooks.py`) maps COBOL copybooks but not the DCLGEN members under `app/app-transaction-type-db2/dcl/`, so the two Db2 tables below were mapped by hand from the legacy DDL. Shared contracts (CVACT01Y / `account`, DCLTRTYP as a record) are mapped by the foundation scope in `modernization/data/shared/DATA_MAPPING.md`._

## Stores in scope
| Legacy store | Type (Db2/VSAM KSDS/ESDS/IMS/seq) | Layout (copybook/DCLGEN/DBD) | PostgreSQL table | Primary key | Notes |
|---|---|---|---|---|---|
| CARDDEMO.TRANSACTION_TYPE | Db2 | `app/app-transaction-type-db2/ddl/TRNTYPE.ddl:1-4`, `dcl/DCLTRTYP.dcl:28-46` | `transaction_type` | `tr_type` | written by COBTUPDT, COTRTLIC, COTRTUPC; read by COTRTLIC, COTRTUPC |
| CARDDEMO.TRANSACTION_TYPE_CATEGORY | Db2 | `app/app-transaction-type-db2/ddl/TRNTYCAT.ddl:1-7`, `dcl/DCLTRCAT.dcl:28-51` | `transaction_type_category` | (`trc_type_code`, `trc_type_category`) | FK to `transaction_type` ON DELETE RESTRICT. Not read or written by poc programs (COTRTUPC includes DCLTRCAT, `cbl/COTRTUPC.cbl:288`, but runs no SQL on it); it matters only because it blocks deletes (BR-COTRTUPC-035, BR-COTRTLIC-026) |
| INPFILE (MNTTRDB2 step input) | sequential, fixed 53-byte records | `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:39-46` | none: stays a file; the Java batch reads the same 53-byte records | n/a | parity input for every COBTUPDT case |
| AWS.M2.CARDDEMO.TRANTYPE.PS, TRANCATG.PS (+ BKUP GDGs) | sequential, written by TRANEXTR | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:65-112` | none | n/a | boundary decision legacy-job-unchanged: TRANEXTR stays on legacy, not migrated in the POC |
| MQ queues CARD.DEMO.REPLY.ACCT, CARD.DEMO.REPLY.DATE, CARD.DEMO.ERROR | IBM MQ | messages built in COACCT01 / CODATE01 | none: messaging adapter in phase 6 | n/a | message layouts are rules BR-COACCT01-004, -016 and BR-CODATE01-002, -012 |

Owned copybooks: COTRTLI and COTRTUP (BMS symbolic maps, become REST request/response DTOs in phase 6), CSDB2RPY and CSDB2RWY (Db2 error-message work areas, no persisted data), DCLTRCAT (host variables for `transaction_type_category`).

## Field decisions requiring review
| Table.column | Legacy field / PIC | Decision | Reason | Approved by |
|---|---|---|---|---|
| transaction_type.tr_type | CHAR(2) / DCL-TR-TYPE X(2) | CHAR(2), no CHECK on digits | the table itself allows any 2 characters; only the screens validate numeric input (BR-COTRTLIC-009, BR-COTRTUPC-010). COBTUPDT inserts whatever the file holds (BR-COBTUPDT-004) | |
| transaction_type.tr_description | VARCHAR(50) / DCL-TR-DESCRIPTION LEN S9(4) COMP + TEXT X(50) | VARCHAR(50), stored exactly as written, trailing spaces kept | COBTUPDT binds a fixed 50-character field and COTRTUPC/COTRTLIC always bind length 50 (BR-COTRTUPC-028, BR-COTRTLIC-030), so Db2 holds space-padded values. Preserving the padding keeps byte parity of the table; trimming is a business decision (open questions on those rules) | |
| transaction_type_category.trc_cat_data | VARCHAR(50) | VARCHAR(50) | as DDL | |
| (sort order) | Db2 for z/OS collation (EBCDIC) | ORDER BY tr_type in the default collation; the column holds only digits in the seed | digits sort the same in EBCDIC and ASCII; codes with letters would differ (open question on BR-COTRTLIC-008) | |
| (delete restriction) | Db2 SQLCODE -532 | PostgreSQL SQLSTATE 23503 | the Java layer maps 23503 to the legacy -532 message path | |
| (lock / timeout) | Db2 SQLCODE -911 | PostgreSQL SQLSTATE 40001 / 40P01 / 55P03 | mapped to the legacy -911 message path (BR-COTRTUPC-030) | |
| (other errors) | Db2 negative SQLCODEs | PostgreSQL SQLSTATE | SQLCODE values are not portable. Messages that show the number (BR-COBTUPDT-008, BR-COTRTLIC-031) cannot match Db2 byte for byte; the Java layer maps the known cases (+100, -532, -803, -911) and reports -999 otherwise. Recorded as a parity caveat | |

## Conversion
- Code page: Db2 EBCDIC to UTF-8 on unload; descriptions are upper-case Latin letters and spaces in the seed.
- Packed/zoned decimal handling and sign conventions: none in these tables. The DCLGEN length fields (S9(4) COMP) are host-variable lengths, not columns.
- Dates (two-digit years; windowing rule if approved): none.
- Low-values/high-values and spaces in numeric fields: n/a.

## Unload / load / reconcile
| Table | Unload method | Load method | Count check | Sum check (columns) | Hash check |
|---|---|---|---|---|---|
| transaction_type | TRANEXTR-style unload (`TRANEXTR.jcl:65-91`) or DSNTIAUL to a delimited file | `COPY` into PostgreSQL, keeping trailing spaces | 7 rows in the legacy seed | n/a (no amounts) | SHA-256 over `tr_type || tr_description` ordered by `tr_type` on both sides |
| transaction_type_category | `TRANEXTR.jcl:93-112` | `COPY` | 18 rows in the legacy seed | n/a | SHA-256 over the 3 columns ordered by key |

## Flyway migrations
| Version | File | Contents |
|---|---|---|
| 2 | `migrated/src/main/resources/db/migration/V2__poc_transaction_type.sql` | `transaction_type`, `transaction_type_category` with PK/FK as in the Db2 DDL |
| 3 | `migrated/src/main/resources/db/migration/V3__poc_transaction_type_seed.sql` | the 7 types and 18 categories from `ctl/DB2LTTYP.ctl` and `ctl/DB2LTCAT.ctl` |

V1 to V3 were applied in order to a fresh PostgreSQL 16 database (`carddemo_p4`). A delete of a referenced type is refused with SQLSTATE 23503, which matches the Db2 ON DELETE RESTRICT.

## Assumptions
- The Db2 unique indexes (`XTRNTYPE.ddl`, `XTRNTYCAT.ddl`) are the same columns as the primary keys, so PostgreSQL's PK indexes replace them.
- The `CARDDEMO.` schema qualifier becomes the application's default schema.

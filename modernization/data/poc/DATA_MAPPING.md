# Data mapping: CardDemo, scope `poc`

_Phase 4. Drafts in `modernization/data/` come from `tools/map_copybooks.py` (copybooks and Db2 DDL/DCLGEN). This document records the reviewed decisions. The phase 4 gate (`tools/data_gate.py`) checks it: every section filled and no placeholder left, every store the scope owns in "Stores in scope", and a row in "Field decisions" (`table.column` or `table.*`, with a decision and a reason) for every draft field flagged `REVIEW REQUIRED`._

The account master used by COACCT01 belongs to the foundation scope (`modernization/data/shared/DATA_MAPPING.md`, `V1__shared_account.sql`); its boundary decision here is legacy-system-of-record. Decisions below are recorded by the delegate approver for this run.

## Stores in scope
| Legacy store | Type (Db2/VSAM KSDS/ESDS/IMS/seq) | Layout (copybook/DCLGEN/DBD) | PostgreSQL table | Primary key | Notes |
|---|---|---|---|---|---|
| DB2:TRANSACTION_TYPE | Db2 | DDL `app/app-transaction-type-db2/ddl/TRNTYPE.ddl:1`, DCLGEN DCLTRTYP | `transaction_type` | `tr_type` | Written by COBTUPDT, COTRTLIC, COTRTUPC. VARCHAR(50) keeps trailing spaces exactly as written. |
| DB2:TRANSACTION_TYPE_CATEGORY | Db2 | DDL `app/app-transaction-type-db2/ddl/TRNTYCAT.ddl:1`, DCLGEN DCLTRCAT | `transaction_type_category` | (`trc_type_code`, `trc_type_category`) | FK to transaction_type ON DELETE RESTRICT (drives the -532 / FK-violation paths of BR-COTRTLIC-028 and BR-COTRTUPC-037). No COBOL program in scope reads it. |
| DSN:INPFILE | seq, FB 53 | COBTUPDT FD (`app/app-transaction-type-db2/cbl/COBTUPDT.cbl:39`) | none (input file) | n/a | Maintenance request file for MNTTRDB2; read with `FixedRecord`, kept as a file. |
| DSN:AWS.M2.CARDDEMO.TRANTYPE.PS | seq, FB 60 | DSNTIAUL SELECT in `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:76` (type 2 + description CHAR(50) + '00000000') | none (extract file) | n/a | Lineage-out to the legacy TRANTYPE job: feed-legacy, same 60-byte layout. |
| DSN:AWS.M2.CARDDEMO.TRANCATG.PS | seq, FB 60 | DSNTIAUL SELECT in `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:106` (code 2 + category 4 + data CHAR(50) + '0000') | none (extract file) | n/a | Lineage-out to the legacy TRANCATG job: feed-legacy. |
| DSN:AWS.M2.CARDDEMO.TRANTYPE.BKUP | GDG, FB 60 | IEBGENER copy of TRANTYPE.PS (`app/app-transaction-type-db2/jcl/TRANEXTR.jcl:35`) | none (backup generation) | n/a | Replaced by object-store versioning of the extract; not migrated as data. |
| DSN:AWS.M2.CARDDEMO.TRANCATG.PS.BKUP | GDG, FB 60 | IEBGENER copy of TRANCATG.PS (`app/app-transaction-type-db2/jcl/TRANEXTR.jcl:46`) | none (backup generation) | n/a | As above. |

## Field decisions requiring review
| Table.column | Legacy field / PIC | Decision | Reason | Approved by |
|---|---|---|---|---|
| csdb2rwy.* | Db2 error-formatting work area (CSDB2RWY: WS-DISP-SQLCODE edited PIC, DSNTIAC text lines OCCURS, REDEFINES of the error code) | No table. Java value type for the Db2 error message text built by COTRTLIC/COTRTUPC; the edited SQLCODE uses `EditedPicture` | Working storage of the error formatter, never persisted | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |
| transaction_type.tr_description | DCL-TR-DESCRIPTION VARCHAR(50) / host PIC X(50) | `VARCHAR(50)`; never trimmed on write | Legacy writes 50 characters with trailing spaces (rules BR-COBTUPDT-004, BR-COTRTUPC-028); parity compares stored values | Cursor agent bc-7b4a844d (delegated by Vinny Thanh, repo owner) |

## Conversion
- Code page: Db2 data is unloaded as character data by DSNTIAUL (the export holds the reference rows as SQL in `app/app-transaction-type-db2/ctl/DB2LTTYP.ctl` and `DB2LTCAT.ctl`), converted to UTF-8 on load; EBCDIC code page is the open question in `modernization/readiness.md`.
- Packed/zoned decimal handling and sign conventions: none; both tables are character-only. The edited SQLCODE in messages (PIC ----9) is reproduced with `EditedPicture`.
- Dates (two-digit years; windowing rule if approved): none in these tables.
- Low-values/high-values and spaces in numeric fields: none numeric; a type code of spaces is accepted by COBTUPDT (rule BR-COBTUPDT-009) and stored as given.

## Unload / load / reconcile
| Table | Unload method | Load method | Count check | Sum check (columns) | Hash check |
|---|---|---|---|---|---|
| transaction_type | DSNTIAUL to TRANTYPE.PS (60 bytes, `TRANEXTR.jcl:76`) | `FixedRecord` reader: cols 1-2 type, 3-52 description, to INSERT | 7 reference rows (`DB2LTTYP.ctl`) | none numeric; count of distinct tr_type | SHA-256 of the 52 data bytes per row, ordered by tr_type |
| transaction_type_category | DSNTIAUL to TRANCATG.PS (60 bytes, `TRANEXTR.jcl:106`) | `FixedRecord` reader: 1-2 code, 3-6 category, 7-56 data, to INSERT | 18 reference rows (`DB2LTCAT.ctl`) | count per trc_type_code | SHA-256 of the 56 data bytes per row, ordered by key |

## Flyway migrations
| Version | File | Contents |
|---|---|---|
| 2 | `migrated/src/main/resources/db/migration/V2__poc_transaction_types.sql` | `transaction_type` (PK tr_type), `transaction_type_category` (PK code+category, FK ON DELETE RESTRICT) |

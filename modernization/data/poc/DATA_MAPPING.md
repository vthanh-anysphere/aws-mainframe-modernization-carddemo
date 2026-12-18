# Data mapping: CardDemo, scope `poc`

_Phase 4, round 6. Drafts in `modernization/data/` come from `tools/map_copybooks.py` (Db2 DDL in `ctl/DB2CREAT.ctl`). This document records the reviewed decisions for the stores the `poc` scope owns (`modernization/scopes/poc/closure.json`). The account store (ACCTDATA) and the DCLTRTYP copybook belong to the `shared` scope (`modernization/data/shared/DATA_MAPPING.md`)._

## Stores in scope
| Legacy store | Type (Db2/VSAM KSDS/ESDS/IMS/seq) | Layout (copybook/DCLGEN/DBD) | PostgreSQL table | Primary key | Notes |
|---|---|---|---|---|---|
| DB2:TRANSACTION_TYPE | Db2 table `CARDDEMO.TRANSACTION_TYPE` (`ddl/TRNTYPE.ddl:1-4`) | DCLGEN DCLTRTYP (owned by `shared`) | `carddemo.transaction_type` | `tr_type` (Db2 PK) | Written by COBTUPDT, COTRTLIC, COTRTUPC; read by TRANEXTR |
| DB2:TRANSACTION_TYPE_CATEGORY | Db2 table `CARDDEMO.TRANSACTION_TYPE_CATEGORY` (`ddl/TRNTYCAT.ddl:1-7`) | DCLGEN DCLTRCAT | `carddemo.transaction_type_category` | (`trc_type_code`, `trc_type_category`) | FK `trc_type_code` → `transaction_type.tr_type` ON DELETE RESTRICT, as in `TRNTYCAT.ddl:5-7`. No POC program writes it, but it makes COBTUPDT's and COTRTUPC's deletes fail for types with categories |
| DSN:INPFILE | seq, RECFM F, LRECL 53 (`COBTUPDT.cbl:39-46`) | FD `WS-INPUT-VARS` in COBTUPDT | none (input file) | n/a | Read as 53-byte fixed records; stays a file in the target batch job |
| DSN:AWS.M2.CARDDEMO.TRANTYPE.PS | seq, 60-byte records written by DSNTIAUL (`jcl/TRANEXTR.jcl:72-84`) | `CHAR(60)` = TR_TYPE ‖ CHAR(50) description ‖ `'00000000'` | none (extract) | n/a | Boundary `feed-legacy`: the target produces the same 60-byte extract so the legacy TRANTYPE job (STEP15) keeps loading the VSAM copy used by CBTRN03C |
| DSN:AWS.M2.CARDDEMO.TRANCATG.PS | seq, 60-byte records (`jcl/TRANEXTR.jcl:102-115`) | `CHAR(60)` = code ‖ category ‖ CHAR(50) data ‖ `'0000'` | none (extract) | n/a | Boundary `feed-legacy`, as above for TRANCATG and CBTRN03C |
| DSN:AWS.M2.CARDDEMO.TRANTYPE.BKUP | GDG backup of TRANTYPE.PS (`jcl/TRANEXTR.jcl:29-38`) | same as TRANTYPE.PS | none | n/a | Backup step stays a file copy in the target job |
| DSN:AWS.M2.CARDDEMO.TRANCATG.PS.BKUP | GDG backup of TRANCATG.PS (`jcl/TRANEXTR.jcl:40-49`) | same as TRANCATG.PS | none | n/a | As above |

## Field decisions requiring review
| Table.column | Legacy field / PIC | Decision | Reason | Approved by |
|---|---|---|---|---|
| transaction_type.tr_description | `TR_DESCRIPTION VARCHAR(50)`; COBTUPDT binds `INPUT-REC-DESC PIC X(50)` (`COBTUPDT.cbl:76,146,173`) | VARCHAR(50); the migrated code stores the full 50 characters including trailing spaces, as the PIC X(50) host variable does | Rule BR-COBTUPDT-006; the harness dump shows length 50 for every row COBTUPDT writes and the seed's natural lengths for seed rows (`golden/poc-cobtupdt-add/TRANSACTION_TYPE.txt`) | Cursor agent bc-3153da93 (round 6 run, poc and shared scopes), delegated by Vinny Thanh, repo owner |
| transaction_type.* | DCLTRTYP host structure with a 49-level length field (`dcl/DCLTRTYP.dcl`) | not mapped as a column | Length prefix of a Db2 VARCHAR host variable, not data | same |
| csdb2rwy.* | Db2 error working storage (`app/app-transaction-type-db2/cpy/CSDB2RWY.cpy`): edited SQLCODE, 88-level processing flag, DSNTIAC message lines (OCCURS) | Not persisted; Java working-storage type in phase 6 | Used by COTRTLIC and COTRTUPC to format Db2 errors for the screen; not a record of any table or file | same |
| transaction_type_category.trc_type_code | `TRC_TYPE_CODE CHAR(2)` | FK with ON DELETE RESTRICT kept | Db2 declares it (`TRNTYCAT.ddl:5-7`); dropping it would let the target delete types the legacy refuses to delete | same |

## Conversion
- Code page: Db2 stores EBCDIC (CCSID to be confirmed, readiness OQ-0-1); unload with DSNTIAUL in the table's CCSID and convert to UTF-8 on load. All columns are single-byte text.
- Packed/zoned decimal handling and sign conventions: none; both tables are character columns only.
- Dates (two-digit years; windowing rule if approved): none in these tables.
- Low-values/high-values and spaces in numeric fields: no numeric columns. Trailing spaces in VARCHAR values are data and are preserved (see the tr_description decision).
- **Open question OQ-4-1:** the seed data disagrees. `ctl/DB2LTTYP.ctl` loads upper-case descriptions (`'PURCHASE'`, and the typo `'REVERAL'`), while `app/data/ASCII/trantype.txt:1-7` holds mixed case (`Purchase`). The parity harness uses the Db2 load cards because they are what CREADB21 runs (`jcl/CREADB21.jcl:72`). A production unload decides.

## Unload / load / reconcile
| Table | Unload method | Load method | Count check | Sum check (columns) | Hash check |
|---|---|---|---|---|---|
| transaction_type | DSNTIAUL `SELECT * ... ORDER BY TR_TYPE` (delimited, VARCHAR lengths kept) | Flyway schema, then `COPY` in a load job | row count equal | n/a (no numeric columns); sum of `octet_length(tr_description)` equal | SHA-256 of `tr_type‖'|'‖tr_description` rows in byte order, the format of `bin/dump-transaction-type.sh` |
| transaction_type_category | DSNTIAUL `SELECT * ... ORDER BY TRC_TYPE_CODE, TRC_TYPE_CATEGORY` | `COPY` after transaction_type (FK order) | row count equal | sum of `octet_length(trc_cat_data)` equal | SHA-256 of the rows in key order |

## Flyway migrations
| Version | File | Contents |
|---|---|---|
| 2 | `migrated/src/main/resources/db/migration/V2__poc_transaction_type.sql` | schema `carddemo`, `transaction_type`, `transaction_type_category` with PKs and the ON DELETE RESTRICT FK |

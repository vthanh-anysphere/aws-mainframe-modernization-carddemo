# Data mapping: <system name>

_Phase 4. Drafts in `modernization/data/` come from `tools/copybook_to_ddl.py`. This document records the reviewed decisions._

## Stores in scope
| Legacy store | Type (Db2/VSAM KSDS/ESDS/IMS/seq) | Layout (copybook/DCLGEN/DBD) | PostgreSQL table | Primary key | Notes |
|---|---|---|---|---|---|

## Field decisions requiring review
| Table.column | Legacy field / PIC | Decision | Reason | Approved by |
|---|---|---|---|---|

## Conversion
- Code page: <e.g. IBM-1140> to UTF-8
- Packed/zoned decimal handling and sign conventions:
- Dates (two-digit years; windowing rule if approved):
- Low-values/high-values and spaces in numeric fields:

## Unload / load / reconcile
| Table | Unload method | Load method | Count check | Sum check (columns) | Hash check |
|---|---|---|---|---|---|

## Flyway migrations
| Version | File | Contents |
|---|---|---|

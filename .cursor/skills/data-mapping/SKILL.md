---
name: data-mapping
description: Map mainframe data (Db2 tables, VSAM files, IMS segments, sequential datasets described by COBOL copybooks) to PostgreSQL with exact types, keys and conversion rules, and write Flyway migrations. Use for phase 4, when converting copybooks to tables, planning data unload/reload, or handling COMP-3, REDEFINES, OCCURS or two-digit dates.
---

# Data mapping to PostgreSQL

## Run the tools first

```bash
python3 tools/map_copybooks.py --inventory modernization/inventory/inventory.json --legacy legacy --out modernization/data
# or for one layout:
python3 tools/copybook_to_ddl.py legacy/copybooks/ACCTREC.CPY --out modernization/data
```

Each layout produces a draft `<table>.sql`, `<Name>Record.java`, and `<table>.mapping.json` (byte offsets, lengths, conversion rule, and review notes). Drafts are a starting point, never the schema of record.

## Type mapping (the opinionated defaults)

| COBOL | PostgreSQL | Java | Note |
|---|---|---|---|
| `PIC S9(p)V9(s)` any usage | `NUMERIC(p+s, s)` | `BigDecimal` | Never `REAL`, `DOUBLE PRECISION`, `float` or `double` |
| `PIC S9(n) COMP/COMP-5`, n<=4 / <=9 / <=18 | `SMALLINT` / `INTEGER` / `BIGINT` | `short` / `int` / `long` | big-endian on file |
| `PIC 9(n)` zoned, no scale | `INTEGER`/`BIGINT` (or `NUMERIC(n,0)` above 18 digits) | `int`/`long` | keep leading-zero semantics in formatting |
| `PIC X(n)` | `CHAR(n)` if n<=8, else `VARCHAR(n)` | `String` | trailing spaces: trim on read, pad on legacy write |
| Db2 `DATE`/`TIMESTAMP` | `DATE`/`TIMESTAMP` | `LocalDate`/`LocalDateTime` | |
| `PIC 9(6)` YYMMDD | keep `INTEGER` until the business decides | `int` | never invent a century; a windowing rule is a business rule |
| 88-levels | `CHECK (col IN (...))` | enum | |
| `OCCURS n` | child table `<parent>_<group>` with an ordinal column | `List<...>` | `OCCURS DEPENDING ON`: store the count |
| `REDEFINES` | one representation plus a discriminator, or separate tables | sealed interface | never drop silently |

## Keys and sources

- **VSAM KSDS:** the record key becomes the primary key, and AIX paths become unique or non-unique indexes. ESDS/RRDS get a surrogate key plus an ordinal for file order.
- **Db2:** carry PKs, FKs and unique constraints over from DDL/DCLGEN. Check isolation level and `WITH HOLD` cursors for behaviour.
- **IMS:** each segment becomes a table, and the parent key becomes an FK. Hierarchical sequence becomes an ordinal column. Preserve GN/GNP traversal order in queries.

## Outputs

1. Flyway migrations: `migrated/src/main/resources/db/migration/V1__<name>.sql`, and so on.
2. `modernization/data/DATA_MAPPING.md` (from `templates/data-mapping.md`). Include field-level mapping, conversion (EBCDIC code page to UTF-8, packed and zoned decimal, sign handling), the unload/reload approach, and reconciliation: record counts, control totals and hash totals per table.
3. Each `REVIEW REQUIRED` note from the drafts must be resolved with a decision and a reason.

---
name: data-mapping
description: Map mainframe data (Db2 tables, VSAM files, IMS segments, sequential datasets described by COBOL copybooks) to PostgreSQL with exact types, keys and conversion rules, and write Flyway migrations. Use for phase 4, when converting copybooks to tables, planning data unload/reload, or handling COMP-3, REDEFINES, OCCURS or two-digit dates.
disable-model-invocation: true
---

# Data mapping to PostgreSQL

## Run the tools first

```bash
python3 tools/map_copybooks.py --inventory modernization/inventory/inventory.json --legacy legacy --out modernization/data
# or for one layout:
python3 tools/copybook_to_ddl.py legacy/copybooks/ACCTREC.CPY --out modernization/data
```

Each layout produces a draft `<table>.sql`, `<Name>Record.java`, and `<table>.mapping.json` (byte offsets, lengths, conversion rule, and review notes). Each Db2 table in the inventory produces a draft `<table>.sql`, `<Table>Row.java` and `<table>.mapping.json` from its `CREATE TABLE` DDL, or from the DCLGEN `EXEC SQL DECLARE ... TABLE` when there is no DDL; a mismatch between the two, a missing primary key, and floating-point, graphic, LOB or unknown Db2 types are flagged `REVIEW REQUIRED`. Drafts are a starting point, never the schema of record.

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
- **IMS:** each segment becomes a table, and the parent key becomes an FK. Hierarchical sequence becomes an ordinal column. Preserve GN/GNP traversal order in queries. The kit parses DBDs and PSBs but not DL/I call arguments (IMS DB is `partial` in the Technology profile section of FINDINGS.md), so decode each program's SSAs and traversal by hand and cite them.

## Outputs

1. Flyway migrations: `migrated/src/main/resources/db/migration/V1__<name>.sql`, and so on.
2. `modernization/data/DATA_MAPPING.md` (from `templates/data-mapping.md`). Include field-level mapping, conversion (EBCDIC code page to UTF-8, packed and zoned decimal, sign handling), the unload/reload approach, and reconciliation: record counts, control totals and hash totals per table.
3. Each `REVIEW REQUIRED` note from the drafts must be resolved with a decision and a reason, as a row in "Field decisions requiring review" (`table.column`, or `table.*` for a decision about the whole layout).

## The phase 4 gate
`tools/data_gate.py` checks the mapping, not only that files exist. It fails when a section of `templates/data-mapping.md` is missing or still has placeholders; a store the scope owns is not in "Stores in scope"; a flagged draft field has no decision with a reason; a migration is misnamed, shares a version with another, still contains `REVIEW REQUIRED`, uses `MONEY`, or uses `REAL`/`DOUBLE PRECISION`/`FLOAT` for a column no decision names that type for (a Db2 `FLOAT` column kept as floating point is a decision, never a default); or a migration has unbalanced parentheses or no final semicolon. Set `commands.migrate` in `modernize.config.json` to have the gate also apply the migrations to a throwaway database (a disposable PostgreSQL plus `flyway migrate`, credentials from the environment); without it the gate checks the files only and says so.

## With scopes
A business scope maps only the copybooks and data stores it owns (`modernization/scopes/<scope>/closure.json`) and writes `modernization/data/<scope>/DATA_MAPPING.md`. Shared copybooks and stores belong to the foundation scope `shared`, which maps them in its own phase 4. The data owner approves that phase before any business scope starts phase 6. Flyway versions stay one global sequence; name files `V<n>__<scope>_<name>.sql`. The approval of a scope's phase 4 covers its mapping and its own Flyway files; editing them afterwards makes the approval stale. Never edit a `V*__shared_*.sql` file from a business scope: a change there makes every scope that uses shared contracts stale in phases 4, 6 and 7, so ask the foundation scope to make it. A store written on both sides of a scope boundary follows the decision in the scope's `SCOPE.md` (`legacy-system-of-record` or `migrate-with-sync-back`).

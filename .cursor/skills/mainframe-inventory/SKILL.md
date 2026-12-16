---
name: mainframe-inventory
description: Inventory and discovery of a mainframe source export (COBOL, copybooks, PL/I, Assembler, JCL, BMS maps, CICS CSD, Db2 DCLGEN/DDL, IMS DBD/PSB). Use for phase 0-1, when sizing a migration, when asked what a legacy codebase contains, or when classifying unknown members.
---

# Mainframe inventory

## Run the tool first

```bash
python3 tools/inventory.py --src legacy --out modernization/inventory/inventory.json --report modernization/inventory/INVENTORY.md
```

It is deterministic and stdlib-only, and it never modifies the source tree. For every program it records PROGRAM-ID, code LOC (comments excluded), COPY/%INCLUDE members, static CALLs, CICS LINK/XCTL targets, maps, files, embedded SQL tables, IMS DL/I and MQ usage, and complexity flags (GO TO, REDEFINES, OCCURS DEPENDING ON, ALTER, COMP-3). For JCL it records job steps and datasets. Each fact carries `file` and `line`.

## Then interpret (this is your job)

1. **Unknown members:** open each one and classify it (control cards, data, utility, vendor). Cite the evidence.
2. **Unresolved references:** split them into missing from the export (ask the owning team), IBM/vendor runtime (DFH*, CEE*, CBLTDLI, MQ*, which the tool already separates), and dynamic targets (a data-name in CALL or XCTL). Dynamic targets are resolved in phase 2.
3. **Batch vs online:** programs with `EXEC CICS` are online. Batch programs with deterministic input and output are the cheapest to prove and usually go first.
4. **Complexity:** Low (< 500 LOC, no REDEFINES/ALTER), Medium, High (> 2,000 LOC, heavy REDEFINES, OCCURS DEPENDING ON, ALTER, or IMS). State the reason.
5. **Data stores:** list every Db2 table, VSAM file, IMS database and sequential dataset with the programs that use it. This feeds phase 4.

Write `modernization/inventory/FINDINGS.md` from `templates/inventory-findings.md`.

## Gotchas

- Fixed-format COBOL: columns 1-6 are sequence numbers, column 7 is the indicator (`*` or `/` is a comment), and code ends at column 72. Line numbers in citations are physical file lines, not sequence numbers.
- `COPY X REPLACING ...` changes names. Read the copybook with the replacement applied.
- Programs called only through CICS transaction ids (CSD `DEFINE TRANSACTION`) look like orphans in the call graph. Check `*.csd` before declaring dead code.
- PL/I `%INCLUDE` and Assembler `COPY` are treated like copybooks. Assembler programs that are callable utilities (date routines, label processing) usually become a small Java library, not a service.

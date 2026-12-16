---
name: mainframe-inventory
description: Inventory and discovery of a mainframe source export (COBOL, copybooks, PL/I, Assembler, JCL and PROCs, BMS maps, CICS CSD, IDCAMS, Db2 DDL/DCLGEN, IMS DBD/PSB, MQSC, Control-M/CA-7 schedules). Use for phase 0-1, when sizing a migration, when asked what a legacy codebase contains, or when classifying unknown members.
---

# Mainframe inventory

## Run the tool first

```bash
python3 tools/inventory.py --src legacy --out modernization/inventory/inventory.json --report modernization/inventory/INVENTORY.md
```

It is deterministic and stdlib-only, and it never modifies the source tree. Every fact carries `file` and physical `line`. It records:

| Artifact | Facts |
|---|---|
| COBOL / PL/I / Assembler | PROGRAM-ID, code LOC, COPY/%INCLUDE/EXEC SQL INCLUDE (with REPLACING), static and dynamic CALLs, CICS commands with LINK/XCTL/START targets, maps, files and queues, SQL tables with operation, IMS DL/I, MQ calls and queue names, SELECT/ASSIGN with organisation and keys, CBL/PROCESS options, complexity flags. Data-name targets are resolved through VALUE clauses and MOVE literals where possible. |
| CICS CSD (DFHCSDUP) | transactions to programs, programs, mapsets, files with DSNAME, TD/TS queues and triggers, DB2ENTRY/DB2TRAN, URIMAPs, groups and lists |
| BMS | mapsets, maps, fields with position, length, attributes, PICIN/PICOUT, initial values |
| JCL / PROCs | jobs, steps, PROC expansion with symbolic and DD overrides, DD/DSN/DISP, COND and IF/THEN/ELSE, in-stream and member control cards, SORT, IDCAMS, IEBGENER, DFSRRC00 (program and PSB from PARM), IKJEFT01 (DSN RUN PROGRAM, BIND), CEEOPTS |
| IDCAMS / LISTCAT | DEFINE CLUSTER/AIX/PATH/GDG/NONVSAM with keys, record sizes and relations; REPRO/BLDINDEX/DELETE; RC logic |
| Db2 | DDL tables, keys, indexes, views, procedures (EXTERNAL NAME), triggers; DCLGEN tables and host variables |
| IMS | DBD segments, fields, datasets; PSB PCBs, PROCOPT, SENSEGs; APPLCTN/TRANSACT |
| MQ / schedulers | MQSC queues and PROCESS triggers; Control-M (XML/JSON) and CA-7 jobs, schedules, predecessors and triggers |

`xref` joins them: programs referenced but missing, programs with no inbound reference or not reachable from an entry point, datasets linking jobs and programs, shared copybooks, Db2 tables used without a definition, mapsets without BMS source, scheduled jobs without JCL. Members it cannot interpret are listed under `parse_gaps`.

## Then interpret (this is your job)

1. **Unknown members and parse gaps:** open each one and classify it (control cards, data, utility, vendor). Cite the evidence.
2. **Unresolved references:** split them into missing from the export (ask the owning team), IBM/vendor runtime (DFH*, CEE*, CBLTDLI, MQ*, which the tool already separates), generated members (BMS symbolic maps, DCLGEN), and dynamic targets (a data-name in CALL or XCTL with no literal found). Dynamic targets are resolved in phase 2.
3. **Entry points:** transactions, batch jobs, scheduler jobs, MQ and TD triggers, stored procedures. A program reached only from one of these is not dead code.
4. **Batch vs online:** programs with `EXEC CICS` are online. Batch programs with deterministic input and output are the cheapest to prove and usually go first.
5. **Complexity:** Low (< 500 LOC, no REDEFINES/ALTER), Medium, High (> 2,000 LOC, heavy REDEFINES, OCCURS DEPENDING ON, ALTER, or IMS). State the reason.
6. **Data stores:** list every Db2 table, VSAM file, GDG, IMS database, queue and sequential dataset with the programs and jobs that use it. This feeds phase 4.
7. **Build options:** note compiler options that change results (TRUNC, ARITH, NUMPROC, DYNAM).

Write `modernization/inventory/FINDINGS.md` from `templates/inventory-findings.md`, then run the gate:

```bash
python3 tools/inventory_gate.py --inventory modernization/inventory/inventory.json --findings modernization/inventory/FINDINGS.md --legacy legacy
```

`examples/inventory-fixtures/` has a small synthetic export with one member per artifact type, an expected `FINDINGS.md`, and `test_inventory.py`.

## Gotchas

- Fixed-format COBOL: columns 1-6 are sequence numbers, column 7 is the indicator (`*` or `/` is a comment), and code ends at column 72. Line numbers in citations are physical file lines, not sequence numbers.
- Assembler-format members (BMS, DBD, PSB, HLASM) continue a statement when column 72 is not blank; everything after the operands is a remark. The tool parses by statement, so remarks never produce references.
- `COPY X REPLACING ...` changes names. Read the copybook with the replacement applied.
- Programs called only through CICS transaction ids (CSD `DEFINE TRANSACTION`), MQ or TD triggers, or the scheduler look like orphans in the call graph. Check `xref.entry_points` before declaring dead code.
- A JCL step running `DFSRRC00`, `IKJEFT01` or a PROC runs an application program that is not in `PGM=`. Use `jobs[].programs_run`, not `steps[].program`.
- CA-7 exports have no single format; lines the tool cannot read are reported as a parse gap rather than guessed.
- PL/I `%INCLUDE` and Assembler `COPY` are treated like copybooks. Assembler programs that are callable utilities (date routines, label processing) usually become a small Java library, not a service.

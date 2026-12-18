---
name: mainframe-inventory
description: Inventory and discovery of a mainframe source export (COBOL, copybooks, PL/I, Assembler, JCL and PROCs, BMS maps, CICS CSD, IDCAMS, Db2 DDL/DCLGEN, IMS DBD/PSB, MQSC, scheduler exports) and the technology profile (which JCL/JES, scheduler, online monitor, data stores, transfer, languages, utilities, security and compiler products are used, and how well the kit supports each). Use for phase 0-1, when sizing a migration, when asked what a legacy codebase contains or which products it uses, or when classifying unknown members.
disable-model-invocation: true
---

# Mainframe inventory

## Run the tool first

```bash
python3 tools/inventory.py --src legacy --out modernization/inventory/inventory.json --report modernization/inventory/INVENTORY.md
```

It is deterministic and stdlib-only, and it never modifies the source tree. Every fact carries `file` and physical `line`. It records:

| Artifact | Facts |
|---|---|
| COBOL / PL/I / Assembler | PROGRAM-ID, code LOC, COPY/%INCLUDE/EXEC SQL INCLUDE (with REPLACING), static and dynamic CALLs, CICS commands with LINK/XCTL/START targets, maps, files and queues, SQL tables with operation, IMS DL/I, MQ calls, queue and queue-manager names (only names moved into MQOD/MQMD name fields or passed to MQCONN; names set at run time are flagged dynamic in `xref.queues.mq_runtime`), SELECT/ASSIGN with organisation and keys, CBL/PROCESS options, complexity flags. Data-name targets are resolved through VALUE clauses and MOVE literals where possible. |
| CICS CSD (DFHCSDUP) | transactions to programs, programs, mapsets, files with DSNAME, TD/TS queues and triggers, DB2ENTRY/DB2TRAN, URIMAPs, groups and lists |
| BMS | mapsets, maps, fields with position, length, attributes, PICIN/PICOUT, initial values |
| JCL / PROCs | jobs, steps, PROC expansion with symbolic and DD overrides, DD/DSN/DISP, COND and IF/THEN/ELSE, in-stream and member control cards, SORT, IDCAMS, IEBGENER, DFSRRC00 (program and PSB from PARM), IKJEFT01 (DSN RUN PROGRAM, BIND), CEEOPTS |
| IDCAMS / LISTCAT | DEFINE CLUSTER/AIX/PATH/GDG/NONVSAM with keys, record sizes and relations; REPRO/BLDINDEX/DELETE; RC logic. LISTCAT record attributes come from each cluster's or AIX's DATA component (AIX key offset is `AXRKP`); a listing whose entry counts disagree with its own end-of-listing summary is reported as a parse gap |
| Db2 | DDL tables, keys, indexes, views, procedures (EXTERNAL NAME), triggers; DCLGEN tables and host variables |
| IMS | DBD segments, fields, datasets; PSB PCBs, PROCOPT, SENSEGs; APPLCTN/TRANSACT |
| MQ / schedulers | MQSC queues and PROCESS triggers; scheduler jobs, schedules, predecessors, triggers and conditions from one plug-in per product in `tools/schedulers/` (Control-M deep; CA-7, IWS for z/OS batch loader, IWS distributed composer, ESP and AutoSys partial; Zeke and Automic detected) |

`xref` joins them: programs referenced but missing, programs with no inbound reference or not reachable from an entry point, datasets linking jobs and programs, shared copybooks, Db2 tables used without a definition, mapsets without BMS source, scheduled jobs without JCL. Members it cannot interpret are listed under `parse_gaps`.

## Technology profile: never assume the stack

`technology_profile` (built by `tools/tech_detect.py`) lists, per category, every product found in the export with up to five `file:line` evidence lines, a member count, and the kit's support level:

| Level | Meaning |
|---|---|
| deep | parsed into structured facts the later phases use |
| partial | some constructs parsed; the rest must be read by hand |
| detected | members found and cited; content not parsed |
| unsupported | no parser and no migration path in the kit; needs a specialist tool or a scoping decision |

| Category | Products recognised |
|---|---|
| Batch job control | z/OS JCL, JES2 and JES3 control statements, VSE JCL and POWER, TSO batch (IKJEFT01), CLIST, REXX, BPXBATCH |
| Job schedulers | the plug-ins in `tools/schedulers/`, from exports or from JCL markers (Control-M `%%` AutoEdit, CA-7 `#JI`, OPC `//*%OPC` and `&OYMD1`, ESP `%ESP...`) |
| Online monitors | CICS, IMS TM, IMS MFS, IDMS-DC, Natural online, ISPF dialogs and panels |
| Data stores | Db2, IMS DB, VSAM, sequential and GDG, IDMS, ADABAS, Datacom |
| Messaging and transfer | IBM MQ, Connect:Direct, FTP, XCOM |
| Languages and 4GLs | COBOL, OS/VS COBOL constructs, Micro Focus directives, OO COBOL, PL/I, Assembler, Natural, Easytrieve, REXX, CLIST |
| Utilities | DFSORT, SyncSort, `PGM=SORT` (product decided by the installation), ICETOOL, IDCAMS, IEBGENER (and GENERATE reformatting), IEBCOPY, IEFBR14, File-AID, ADRDSSU, Db2 utilities, other IBM utilities by program name |
| Security | RACF, ACF2, Top Secret, product-neutral SAF calls (RACROUTE) |
| Compiler and runtime | Enterprise COBOL and OS/VS COBOL compiler steps and options, PL/I options, LE runtime options (CEEOPTS, CEEXOPT) and callable services, Db2 precompile/BIND, CICS translator, binder |

`gaps` lists every detected product below deep support; the gate requires each to be named in the FINDINGS.md section "Technology profile". `open_points` lists what the export cannot answer (JES flavour, which scheduler runs the jobs, what `PGM=SORT` is, which security product). A scheduler found only through JCL markers is `detected` until its export is added. Members of a product with no parser (REXX, MFS, Natural, Easytrieve, panels) stay `unknown`; `INVENTORY.md` names the product next to each one.

To add a scheduler, add one module to `tools/schedulers/` with `ID`, `NAME`, `KIND`, `SUPPORT`, `NOTE`, `SNIFF`, `parse(lines, rel)` and optional `JCL_MARKERS`; `tools/schedulers/__init__.py` documents the contract. To add another product, add it to `PRODUCTS` and `RULES` (or `STEP_PRODUCTS`) in `tools/tech_detect.py` with a synthetic fixture under `examples/inventory-fixtures/technology/legacy`.

## Knowledge-source intake (first step of phase 1)

Before interpreting, ask the user once, with a structured question, which external sources to consult (documentation, wikis, runbooks, SME notes, tickets) and what each should inform: `technology`, `programs`, `transactions`, `batch`, `data`, `interfaces`, `rules`, `waves`. Record each answer; never hand-edit secrets into the file:

```bash
python3 tools/knowledge.py add --title "Batch runbook" --kind runbook --path docs/runbook.md --informs batch,data --purpose "Job order and restart steps"
python3 tools/knowledge.py add --title "Tickets" --kind ticket --mcp-server <server> --ref "project X, label batch" --credentials-env TRACKER_TOKEN --informs batch --purpose "Known incidents"
python3 tools/knowledge.py init --none "<why no external source applies>"    # only if the user names none
```

`knowledge-sources.json` holds references only. A source that needs a token names the environment variable (`credentials_env`); `add` and the gate refuse tokens, passwords and credentials in URLs. Read each source (MCP tools in the IDE, or the file itself) and write `modernization/knowledge/claims.json` from `templates/knowledge-claims.json`: list every source in `sources_reviewed` with what you read, and record each statement that bears on the migration as a claim with its locator (`path:line` for files, page or ticket id otherwise), subject (`program:X`, `transaction:X`, `job:X`, `dataset:X`, `copybook:X`, `table:X`, `queue:X`, `mapset:X`, `technology:X` or `system`), verdict and the code lines. Add a `check` (for example `{"property": "runs", "value": "PGMA"}`) when the inventory can test the claim; the gate then confirms the verdict. **The code is authoritative.** When a source contradicts it, set `verdict: contradicts` and say in `code_behaviour` what the code does; never change the inventory or the code to match a document. Use `unverified` with a `note` for what the code cannot settle, and carry it into FINDINGS.md open questions.

```bash
python3 tools/knowledge.py check --inventory modernization/inventory/inventory.json --legacy legacy
```

The wiki (`modernization/wiki/`) shows each claim on its subject's page, lists every contradiction with both citations, and ends each page with its Sources and Contradictions; the runner rebuilds it after each gate. Its code citations open the legacy file on GitHub or GitHub Enterprise, pinned to the commit (`python3 tools/source_links.py` shows the base URL and commit it derived). The knowledge-sources file lives at `paths.knowledgeSources` (default `knowledge-sources.json`); `knowledge.py` reads that from `modernize.config.json`.

## Then interpret (this is your job)

0. **Technology profile:** open the evidence for each product and confirm it. For each gap, say what it means for the migration (read by hand later, specialist tool, or out of scope) and who decides. Answer or escalate each open point.
1. **Unknown members and parse gaps:** open each one and classify it (control cards, data, utility, vendor). Cite the evidence.
2. **Unresolved references:** split them into missing from the export (ask the owning team), IBM/vendor runtime (DFH*, CEE*, CBLTDLI, MQ*, which the tool already separates), generated members (BMS symbolic maps, DCLGEN), and dynamic targets (a data-name in CALL or XCTL with no literal found). Dynamic targets are resolved in phase 2.
3. **Entry points:** transactions, batch jobs, scheduler jobs, MQ and TD triggers, stored procedures. A program reached only from one of these is not dead code.
4. **Batch vs online:** programs with `EXEC CICS` are online. Batch programs with deterministic input and output are the cheapest to prove and usually go first.
5. **Complexity:** Low (< 500 LOC, no REDEFINES/ALTER), Medium, High (> 2,000 LOC, heavy REDEFINES, OCCURS DEPENDING ON, ALTER, or IMS). State the reason.
6. **Data stores:** list every Db2 table, VSAM file, GDG, IMS database, queue and sequential dataset with the programs and jobs that use it. This feeds phase 4.
7. **Build options:** note compiler options that change results (TRUNC, ARITH, NUMPROC, DYNAM).

Write `modernization/inventory/FINDINGS.md` from `templates/inventory-findings.md`. While you iterate, run the gate tool directly:

```bash
python3 tools/inventory_gate.py --inventory modernization/inventory/inventory.json --findings modernization/inventory/FINDINGS.md --legacy legacy
```

Then record the phase gate through the runner, which runs the same check, the knowledge check and the file checks and writes the result to `.runner-state.json`: `node <kit>/runner/modernize.mjs gate 1-inventory`. Phase 0 is recorded the same way with `gate 0-readiness`.

`examples/inventory-fixtures/` has a small synthetic export with one member per artifact type, an expected `FINDINGS.md`, and `test_inventory.py`; `technology/legacy` has one small member per detected product, tested by `test_technology.py`.

## Gotchas

- Fixed-format COBOL: columns 1-6 are sequence numbers, column 7 is the indicator (`*` or `/` is a comment), and code ends at column 72. Line numbers in citations are physical file lines, not sequence numbers.
- Assembler-format members (BMS, DBD, PSB, HLASM) continue a statement when column 72 is not blank; everything after the operands is a remark. The tool parses by statement, so remarks never produce references.
- `COPY X REPLACING ...` changes names. Read the copybook with the replacement applied.
- Programs called only through CICS transaction ids (CSD `DEFINE TRANSACTION`), MQ or TD triggers, or the scheduler look like orphans in the call graph. Check `xref.entry_points` before declaring dead code.
- A JCL step running `DFSRRC00`, `IKJEFT01` or a PROC runs an application program that is not in `PGM=`. Use `jobs[].programs_run`, not `steps[].program`.
- CA-7 exports have no single format. The plug-in reads batch terminal input and LJOB listings (`JOB=` under TRIGGERED JOBS is a trigger, under REQUIREMENTS a predecessor; job names longer than 8 characters are invalid and their blocks are skipped); lines the tool cannot read are reported as a parse gap rather than guessed. The same holds for statements other scheduler plug-ins recognise but do not interpret (for example IWS special resources, ESP IF/DO logic).
- JES3 statements (`//*MAIN`, `//*NET`) look like JCL comments, and JES2 statements (`/*JOBPARM`) are skipped by the JCL parser. `//*NET` defines job dependencies outside any scheduler; read them by hand.
- `PGM=SORT` is an alias: the installation decides whether it runs DFSORT or SyncSort. Do not assume DFSORT.
- VSE JCL (`// JOB`, `// DLBL`, `/&`) is classified `vse_jcl` and not parsed as z/OS JCL.
- PL/I `%INCLUDE` and Assembler `COPY` are treated like copybooks. Assembler programs that are callable utilities (date routines, label processing) usually become a small Java library, not a service.

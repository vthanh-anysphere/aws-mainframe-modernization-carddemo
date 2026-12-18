# Inventory findings: <system name>

_Phase 1. Interprets `inventory.json` (facts) and adds judgment. Every table row cites at least one physical `file:line`. `tools/inventory_gate.py` checks the sections, the citations, and that every item in the "must explain" lists of `INVENTORY.md` is named here._

## Summary
- Programs: N (batch N, online N). Code LOC: COBOL N, PL/I N, Assembler N.
- Entry points: CICS transactions N, batch jobs N, scheduled jobs N, MQ/TD triggers N.
- Data stores: Db2 tables N, VSAM clusters N, GDG bases N, IMS databases N, MQ queues N, sequential datasets N.

## Technology profile
_Which product the system uses for each component (batch job control and JES, scheduler, online monitor, data stores, messaging and transfer, languages, utilities, security, compiler and runtime), from the "Technology profile" section of `INVENTORY.md`. Name every product listed there under "Technology gaps" (kit support partial, detected only or not supported) and say what the gap means: read by hand in a later phase, needs a specialist tool, or a scoping decision, and who decides. Also answer what was not determinable from the export (JES flavour, scheduler, sort product, security product)._

| Category | Product | Kit support | Gap and plan | Evidence |
|---|---|---|---|---|

## Classified unknown members
| File | Class | Evidence |
|---|---|---|

## Parse gaps
_Members the tool read but could not fully interpret. Say what the member is and whether anything in it matters._

| File | What it is | Matters? | Evidence |
|---|---|---|---|

## Unresolved references
| Reference | Type (missing / vendor / generated / dynamic) | Referenced from | Action / owner |
|---|---|---|---|

## Programs referenced but missing
_Programs a transaction, job step, CALL, LINK/XCTL, stored procedure or trigger expects, with no source in the export._

| Program | Referenced by | Likely cause | Action / owner |
|---|---|---|---|

## Programs with no inbound reference
_Candidates for dead code. Check scheduler definitions, CSD lists and vendor exits before declaring one dead._

| Program | Evidence searched | Verdict |
|---|---|---|

## Online entry points
_CICS transactions, the program each starts, its BMS mapsets, CICS files (with DSN) and queues._

| Transid | Program | Mapsets | Files / queues | Source |
|---|---|---|---|---|

## Batch jobs and schedule
_Per job: application programs run (including those started through DFSRRC00, IKJEFT01/DSN RUN or a PROC), utilities, COND/IF logic, and scheduler predecessors._

| Job | Programs | Utilities / control cards | Runs after | Source |
|---|---|---|---|---|

## Data stores and users
_Db2 tables, VSAM clusters/AIX/paths, GDG bases, IMS databases, MQ and TD queues, sequential datasets. Name the jobs and programs that read or write each one._

| Store | Type | Definition | Programs (read/write) | Jobs |
|---|---|---|---|---|

## Shared copybooks
_Copybooks used by more than one program or as the record layout of a file. These are contracts between programs and must change together._

| Copybook | Programs | Files / datasets it describes | Source |
|---|---|---|---|

## Build and runtime options
_Compiler options (CBL/PROCESS and compile steps), link-edit, Db2 BIND, Language Environment runtime options. Note any that change behaviour (TRUNC, ARITH, NUMPROC, DYNAM)._

| Option set | Applies to | Behaviour impact | Source |
|---|---|---|---|

## Programs by complexity
| Program | Runtime | LOC | Complexity | Why |
|---|---|---|---|---|

## Open questions

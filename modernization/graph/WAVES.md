# Migration waves: CardDemo

**Status: PROPOSED.** After `modernize.mjs gate 2-graph` passes, the architecture lead approves with `node <kit>/runner/modernize.mjs approve 2-graph --by "Name, role"`.

Source: `modernization/graph/waves.json` and `graph.json` from `tools/depgraph.py` (6 waves, 46 programs). Assumptions are listed at the end.

## Dynamic call/XCTL resolutions
| Caller | Variable | Resolved targets | Evidence (file:line) |
|---|---|---|---|
| COMEN01C | CDEMO-MENU-OPT-PGMNAME (main menu table, indexed by WS-OPTION) | COACTVWC, COACTUPC, COCRDLIC, COCRDSLC, COCRDUPC, COTRN00C, COTRN01C, COTRN02C, CORPT00C, COBIL00C, COPAUS0C (navigation) | `app/cbl/COMEN01C.cbl:185`, `app/cpy/COMEN02Y.cpy:28`-`:89`, `app/cpy/COMEN02Y.cpy:97` |
| COADM01C | CDEMO-ADMIN-OPT-PGMNAME (admin menu table) | COUSR00C, COUSR01C, COUSR02C, COUSR03C, COTRTLIC, COTRTUPC (navigation) | `app/cbl/COADM01C.cbl:146`, `app/cpy/COADM02Y.cpy:29`-`:53`, `app/cpy/COADM02Y.cpy:59` |
| COTRTLIC | CDEMO-TO-PROGRAM (PF3 exit) | COADM01C (literal `LIT-ADMINPGM`) or the caller in CDEMO-FROM-PROGRAM. Not written to `dynamic_targets.json` on purpose: the inventory lists the candidates, and this run checks that `scope.py` now uses them (round 3 R3-9) | `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:47`, `:603`, `:605`, `:621` |
| COTRTLIC | LIT-ADDTPGM (PF2 add) | COTRTUPC (static literal, already an edge in graph.json) | `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:50`, `:649` |

The same two menu resolutions are in `modernization/graph/dynamic_targets.json`.

## Shared contracts (settle in phase 4 first)
| Copybook | Used by N programs | Becomes (record / table) |
|---|---|---|
| COCOM01Y | 21 | `CommArea` record (CICS COMMAREA, navigation state) in the facade |
| COTTL01Y | 21 | screen title constants |
| CSDAT01Y | 21 | date/time helper record |
| CSMSG01Y | 21 | common message constants |
| CVACT03Y | 14 | `card_xref` table / record |
| CVACT01Y | 14 | `account` table / record |
| CSUSR01Y | 14 | `app_user` table / record |
| CVTRA05Y | 11 | `transaction` table / record |
| CVCUS01Y | 10 | `customer` table / record |
| CVACT02Y | 10 | `card` table / record |
| CIPAUDTY, CIPAUSMY, PAUTBPCB, IMSFUNCS | 8 / 7 / 3 / 3 | IMS authorization segments; later scope |
| CSMSG02Y, CSSTRPFY | 7 / 7 | message / PF-key helpers |
| CVCRD01Y | 7 | card work areas |
| DCLTRTYP | 3 | `transaction_type` table (Db2 DCLGEN); used by the POC |

## First slice
- Scope: `poc` = modules `app/app-vsam-mq` (COACCT01, CODATE01) and `app/app-transaction-type-db2` (COBTUPDT, COTRTLIC, COTRTUPC), with the foundation scope `shared`. POC: stops after phase 7.
- Why this slice: the sponsor chose the same two optional modules as the previous run, so results can be compared. It contains one batch program with known inputs and outputs (COBTUPDT: the MNTTRDB2 job's 53-byte INPFILE against TRANSACTION_TYPE), which can be proved by running the legacy code. The online programs (CICS + Db2, CICS + MQ) cannot run here, so they are not measured. This departs from the prompt's "batch jobs first" advice; the trade-off is recorded here and in SCOPE.md.
- Parity cases: COBTUPDT add/update/delete/error cases run against PostgreSQL via Open-COBOL-ESQL (phase 5). COTRTLIC, COTRTUPC, COACCT01, CODATE01: not measured.

## Scheduler order
Two schedulers are present: CA-7 (`app/scheduler/CardDemo.ca7`, the daily batch) and Control-M (`app/scheduler/CardDemo.controlm`, the daily backup plus weekly and monthly folders). `waves.json` -> `scheduler` uses 36 job edges from both.

| Item | Jobs / programs | Decision | Evidence (file:line) |
|---|---|---|---|
| Next-cycle link (start-of-day job: CLOSEFIL) | OPENFIL -> CLOSEFIL | ignored for order; CLOSEFIL closes the CICS files, so it is the real start of the batch window | `app/scheduler/CardDemo.ca7:532` |
| Next-cycle link (start-of-day job: CLOSEFIL) | WAITSTEP -> CLOSEFIL | ignored for order; same loop | `app/scheduler/CardDemo.ca7:303` |
| Next-cycle link (start-of-day job: CLOSEFIL) | WAITSTEP -> CLOSEFIL | ignored for order; same loop | `app/scheduler/CardDemo.ca7:335` |
| Gap: CA-7 job names longer than 8 characters | CLOSEFIL1, CLOSEFIL2 | not read by the tool; read by hand: CLOSEFIL triggers CLOSEFIL1 and CLOSEFIL2 (both run JCL member CLOSEFIL), which trigger TRANCATG and TCATBALF. Those jobs run only IDCAMS, so wave order is unaffected; the edges CLOSEFIL -> CLOSEFIL1 -> TRANCATG and CLOSEFIL -> CLOSEFIL2 -> TCATBALF are missing from graph.json | `app/scheduler/CardDemo.ca7:216`, `:217`, `:220`, `:244`; `app/jcl/TRANCATG.jcl:22`, `app/jcl/TCATBALF.jcl:22` |
| Gap: 208 "JOB INFORMATION" lines not interpreted | all CA-7 jobs | accepted; they carry listing metadata, not dependencies | `app/scheduler/CardDemo.ca7` |
| Order conflict (not reported by the tool): jobs merged across schedulers by name | MNTTRDB2 (Control-M WEEKLY) -> CLOSEFIL | The weekly Control-M CLOSEFIL (folder WEEKLY-DisclosureGroupsRefresh) waits on MNTTRDB2. depgraph merges it with the daily CA-7 CLOSEFIL, so CBACT01C, CBACT04C, CBSTM03A and CBPAUP0C are listed as `scheduled_after` COBTUPDT. That is false for the daily run. Decision: ignore this edge for the daily jobs. It changes no POC decision, because COBTUPDT is wave 0 either way | `app/scheduler/CardDemo.controlm:33`, `:35` |
| Unbroken cycles / order conflicts reported by the tool | none | - | `waves.json` |

## Technology handling
_Every program that uses a product below deep kit support._
| Program | Product (kit support) | Wave | Treatment |
|---|---|---|---|
| COPAUS0C | IMS DB (partial) | 0 | Hand work: DL/I calls become a repository over PostgreSQL tables mapped from the PSB/DBD segments; not in the POC (`app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl`) |
| COPAUA0C | IMS DB (partial) | 0 | Hand work: DL/I calls become a repository over PostgreSQL tables mapped from the PSB/DBD segments; not in the POC (`app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl`) |
| COPAUA0C | IBM MQ (partial) | 0 | Hand work: MQ API calls become a Spring JMS/messaging adapter; CMQ* copybooks are missing from the export, so field layouts are confirmed with the owner first (`app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl`) |
| CBTRN03C | LE callable services (partial) | 0 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBTRN03C.cbl`) |
| COACCT01 | IBM MQ (partial) | 0 | Hand work: MQ API calls become a Spring JMS/messaging adapter; CMQ* copybooks are missing from the export, so field layouts are confirmed with the owner first (`app/app-vsam-mq/cbl/COACCT01.cbl`) |
| CBTRN01C | LE callable services (partial) | 0 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBTRN01C.cbl`) |
| CODATE01 | IBM MQ (partial) | 0 | Hand work: MQ API calls become a Spring JMS/messaging adapter; CMQ* copybooks are missing from the export, so field layouts are confirmed with the owner first (`app/app-vsam-mq/cbl/CODATE01.cbl`) |
| CBEXPORT | LE callable services (partial) | 0 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBEXPORT.cbl`) |
| CBIMPORT | LE callable services (partial) | 0 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBIMPORT.cbl`) |
| PAUDBLOD | IMS DB (partial) | 0 | Hand work: DL/I calls become a repository over PostgreSQL tables mapped from the PSB/DBD segments; not in the POC (`app/app-authorization-ims-db2-mq/cbl/PAUDBLOD.CBL`) |
| PAUDBUNL | IMS DB (partial) | 0 | Hand work: DL/I calls become a repository over PostgreSQL tables mapped from the PSB/DBD segments; not in the POC (`app/app-authorization-ims-db2-mq/cbl/PAUDBUNL.CBL`) |
| DBUNLDGS | IMS DB (partial) | 0 | Hand work: DL/I calls become a repository over PostgreSQL tables mapped from the PSB/DBD segments; not in the POC (`app/app-authorization-ims-db2-mq/cbl/DBUNLDGS.CBL`) |
| CSUTLDTC | LE callable services (partial) | 0 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CSUTLDTC.cbl`) |
| COBDATFT | Assembler (partial) | 0 | Hand work: rewrite by hand from the source (wait / date format), proved by parity on its callers (`app/asm/COBDATFT.asm`) |
| MVSWAIT | Assembler (partial) | 0 | Hand work: rewrite by hand from the source (wait / date format), proved by parity on its callers (`app/asm/MVSWAIT.asm`) |
| CBSTM03A | LE callable services (partial) | 1 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBSTM03A.CBL`) |
| CBACT04C | LE callable services (partial) | 1 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBACT04C.cbl`) |
| COPAUS1C | IMS DB (partial) | 1 | Hand work: DL/I calls become a repository over PostgreSQL tables mapped from the PSB/DBD segments; not in the POC (`app/app-authorization-ims-db2-mq/cbl/COPAUS1C.cbl`) |
| CBACT01C | LE callable services (partial) | 1 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBACT01C.cbl`) |
| CBPAUP0C | IMS DB (partial) | 1 | Hand work: DL/I calls become a repository over PostgreSQL tables mapped from the PSB/DBD segments; not in the POC (`app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl`) |
| CBTRN02C | LE callable services (partial) | 2 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBTRN02C.cbl`) |
| CBACT02C | LE callable services (partial) | 2 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBACT02C.cbl`) |
| CBCUS01C | LE callable services (partial) | 3 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBCUS01C.cbl`) |
| CBACT03C | LE callable services (partial) | 4 | Hand work: CEE* date/condition services become java.time / exception handling, each call site cited in phase 3 rules (`app/cbl/CBACT03C.cbl`) |


## Waves
| Wave | Programs | LOC | Runtime | Depends on (calls / schedule) | Parity cases |
|---|---|---|---|---|---|
| 0 | COPAUS0C, COPAUA0C, COADM01C+COMEN01C+COSGN00C, CBTRN03C, COUSR00C, COTRN00C, COACCT01, COBIL00C, CBTRN01C, CODATE01, CBEXPORT, CBIMPORT, COUSR02C, COUSR03C, PAUDBLOD, COTRN01C, PAUDBUNL, COPAUS2C, COUSR01C, DBUNLDGS, COBTUPDT, CBSTM03B, CSUTLDTC, COBDATFT, MVSWAIT | 8587 | batch/online | - | poc: COBTUPDT cases (phase 5) |
| 1 | COACTUPC, COTRTUPC, COCRDUPC, COCRDLIC, CBSTM03A, COACTVWC, COCRDSLC, COTRN02C, CBACT04C, CORPT00C, COPAUS1C, CBACT01C, CBPAUP0C | 11774 | batch/online | after COBTUPDT; calls CBSTM03B; calls COADM01C; calls COBDATFT; calls COMEN01C; calls COPAUS0C; calls COPAUS2C; calls CSUTLDTC | poc: online, not measured |
| 2 | COTRTLIC, CBTRN02C, CBACT02C | 2345 | batch/online | after CBACT01C; after CBPAUP0C; calls COTRTUPC | poc: online, not measured |
| 3 | CBCUS01C | 130 | batch | after CBACT02C | later scope |
| 4 | CBACT03C | 130 | batch | after CBCUS01C | later scope |
| 5 | COBSWAIT | 13 | batch | after CBACT03C; after CBACT04C; after CBSTM03A; after CBTRN02C; after COBTUPDT; calls MVSWAIT | later scope |

## Assumptions
- The menu tables are fixed at compile time; no other code moves into CDEMO-MENU-OPT-PGMNAME or CDEMO-ADMIN-OPT-PGMNAME (checked by grep of `app/`).
- COCRDSEC (listed in the CSD but missing from the export) is outside the POC; it stays a missing program.
- CBTRN01C has no job that runs it; it stays in wave 0 but is not scheduled.
- Online programs in the POC cannot run here (no CICS), so they are not measured in phase 7.

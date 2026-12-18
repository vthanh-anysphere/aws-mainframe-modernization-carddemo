# Migration waves: AWS CardDemo (fork)

**Status: PROPOSED.** After `modernize.mjs gate 2-graph` passes, the architecture lead approves with `node <kit>/runner/modernize.mjs approve 2-graph --by "Name, role"`.

## Dynamic call/XCTL resolutions
| Caller | Variable | Resolved targets | Evidence (file:line) |
|---|---|---|---|
| COADM01C | CDEMO-ADMIN-OPT-PGMNAME | COUSR00C, COUSR01C, COUSR02C, COUSR03C, COTRTLIC, COTRTUPC | `app/cbl/COADM01C.cbl:146`, `app/cpy/COADM02Y.cpy:29`, `app/cpy/COADM02Y.cpy:49`, `app/cpy/COADM02Y.cpy:53` |
| COMEN01C | CDEMO-MENU-OPT-PGMNAME | COACTVWC, COACTUPC, COCRDLIC, COCRDSLC, COCRDUPC, COTRN00C, COTRN01C, COTRN02C, CORPT00C, COBIL00C, COPAUS0C | `app/cbl/COMEN01C.cbl:185`, `app/cpy/COMEN02Y.cpy:28`, `app/cpy/COMEN02Y.cpy:89` |
| COTRTLIC, COTRTUPC, COADM01C, COMEN01C | CDEMO-TO-PROGRAM | set from the COMMAREA before XCTL; the POC programs return to COADM01C (admin menu). Left to `tools/scope.py` (inventory candidates) and the scope boundary. | `app/cbl/COADM01C.cbl:169` |

Also recorded in `modernization/graph/dynamic_targets.json`.

## Shared contracts (settle in phase 4 first)
| Copybook | Used by N programs | Becomes (record / table) |
|---|---|---|
| COCOM01Y | 21 | CICS COMMAREA record in the online facade (not a table) |
| CVACT01Y | 14 | `account` table (ACCTDATA) in the `shared` foundation scope |
| CVACT03Y | 14 | card cross-reference table (deferred until a scope needs it) |
| CSUSR01Y | 14 | user security table (deferred) |
| CVTRA05Y | 11 | transaction table (deferred) |
| COTTL01Y, CSDAT01Y, CSMSG01Y | 21 | screen title/date/message constants in the facade |
| DCLTRTYP | 3 | `transaction_type` table (DCLGEN of TRANSACTION_TYPE); used only by the transaction-type app |

## First slice
- Scope: proof of concept `poc` = `app/app-vsam-mq` + `app/app-transaction-type-db2` (COBTUPDT, COTRTLIC, COTRTUPC, COACCT01, CODATE01), with the `shared` foundation scope for the account record. Pilot inside it: **COBTUPDT** (batch, MNTTRDB2).
- Why this slice: the sponsor asked for the two smallest self-contained apps. COBTUPDT is a batch job with known inputs (53-byte INPFILE) and outputs (SYSTSPRT, return code, table contents), so it is the end-to-end testable pilot. This conflicts with the prompt's "batch first" only for the online programs, which follow the pilot once the data layer (`transaction_type`) exists.
- Parity cases: goldens only for COBTUPDT (Open-COBOL-ESQL against PostgreSQL loaded from the legacy DDL); CICS/MQ cases are recorded but not measurable here.

## Scheduler order
_CA-7 (partial) and Control-M (deep) both schedule the nightly batch; both were merged by `depgraph.py`._
| Item | Jobs / programs | Decision | Evidence (file:line) |
|---|---|---|---|
| Next-cycle link (start-of-day job: CLOSEFIL) | OPENFIL -> CLOSEFIL | ignored for order; the nightly loop starts at CLOSEFIL (closes CICS files before batch), confirmed from the CA-7 trigger | `app/scheduler/CardDemo.ca7:532` |
| Next-cycle link (start-of-day job: CLOSEFIL) | WAITSTEP -> CLOSEFIL | ignored for order; the nightly loop starts at CLOSEFIL (closes CICS files before batch), confirmed from the CA-7 trigger | `app/scheduler/CardDemo.ca7:303` |
| Next-cycle link (start-of-day job: CLOSEFIL) | WAITSTEP -> CLOSEFIL | ignored for order; the nightly loop starts at CLOSEFIL (closes CICS files before batch), confirmed from the CA-7 trigger | `app/scheduler/CardDemo.ca7:335` |
| Gap: CA-7 CLOSEFIL1/CLOSEFIL2 not read | CLOSEFIL -> CLOSEFIL1, CLOSEFIL2 | No effect on the POC; open question OQ-1-5 before batch waves | `app/scheduler/CardDemo.ca7:216` |
| Gap: CA-7 JOB INFORMATION lines | all CA-7 jobs | Operational metadata only; ignored | `app/scheduler/CardDemo.ca7:210` |
| Order conflict (not flagged by the tool) | Control-M MNTTRDB2 -> CLOSEFIL (weekly) merged with the CA-7 daily CLOSEFIL; so CBSTM03A, CBACT04C, CBACT01C, CBPAUP0C show `scheduled_after` COBTUPDT | Ignored for wave order: COBTUPDT only maintains TRANSACTION_TYPE, which none of these read. Kit finding (round 3 R3-1, still open). | `app/scheduler/CardDemo.controlm:33`, `app/scheduler/CardDemo.ca7:18` |
| Edge kept | Control-M MNTTRDB2 -> TRANEXTR | Kept: TRANEXTR unloads the table COBTUPDT maintains | `app/scheduler/CardDemo.controlm:58` |

## Technology handling
| Program | Product (kit support) | Wave | Treatment |
|---|---|---|---|
| COPAUS0C | IMS DB (partial) | 0 | Out of POC scope; DL/I SSAs read by hand when the authorization app is scoped. |
| COPAUA0C | IMS DB (partial) | 0 | Out of POC scope; DL/I SSAs read by hand when the authorization app is scoped. |
| COPAUA0C | IBM MQ (partial) | 0 | MQ request/reply read by hand; port + adapter in Java; CMQ constants not invented; not measurable off-host (no MQ runtime). |
| CBTRN03C | LE callable services (partial) | 0 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| COACCT01 | IBM MQ (partial) | 0 | POC scope. MQ request/reply read by hand; port + adapter in Java; CMQ constants not invented; not measurable off-host (no MQ runtime). |
| CBTRN01C | LE callable services (partial) | 0 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| CODATE01 | IBM MQ (partial) | 0 | POC scope. MQ request/reply read by hand; port + adapter in Java; CMQ constants not invented; not measurable off-host (no MQ runtime). |
| CBEXPORT | LE callable services (partial) | 0 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| CBIMPORT | LE callable services (partial) | 0 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| PAUDBLOD | IMS DB (partial) | 0 | Out of POC scope; DL/I SSAs read by hand when the authorization app is scoped. |
| PAUDBUNL | IMS DB (partial) | 0 | Out of POC scope; DL/I SSAs read by hand when the authorization app is scoped. |
| DBUNLDGS | IMS DB (partial) | 0 | Out of POC scope; DL/I SSAs read by hand when the authorization app is scoped. |
| CSUTLDTC | LE callable services (partial) | 0 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| COBDATFT | Assembler (partial) | 0 | Read by hand when scoped. |
| MVSWAIT | Assembler (partial) | 0 | Read by hand when scoped. |
| CBSTM03A | LE callable services (partial) | 1 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| CBACT04C | LE callable services (partial) | 1 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| COPAUS1C | IMS DB (partial) | 1 | Out of POC scope; DL/I SSAs read by hand when the authorization app is scoped. |
| CBACT01C | LE callable services (partial) | 1 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| CBPAUP0C | IMS DB (partial) | 1 | Out of POC scope; DL/I SSAs read by hand when the authorization app is scoped. |
| CBTRN02C | LE callable services (partial) | 2 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| CBACT02C | LE callable services (partial) | 2 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| CBCUS01C | LE callable services (partial) | 3 | CEE date services reproduced by hand with a cited test when the program is scoped. |
| CBACT03C | LE callable services (partial) | 4 | CEE date services reproduced by hand with a cited test when the program is scoped. |

## Waves
| Wave | Programs | LOC | Runtime | Depends on (calls / schedule) | Parity cases |
|---|---|---|---|---|---|
| 0 | COPAUS0C, COPAUA0C, COADM01C, COMEN01C, COSGN00C, CBTRN03C, COUSR00C, COTRN00C, COACCT01, COBIL00C, CBTRN01C, CODATE01, CBEXPORT, CBIMPORT, COUSR02C, COUSR03C, PAUDBLOD, COTRN01C, PAUDBUNL, COPAUS2C, COUSR01C, DBUNLDGS, COBTUPDT, CBSTM03B, CSUTLDTC, COBDATFT, MVSWAIT | 8587 | batch, online | - | poc-* (see phase 5) |
| 1 | COACTUPC, COTRTUPC, COCRDUPC, COCRDLIC, CBSTM03A, COACTVWC, COCRDSLC, COTRN02C, CBACT04C, CORPT00C, COPAUS1C, CBACT01C, CBPAUP0C | 11774 | batch, online | CBSTM03B, COADM01C, COBDATFT, COBTUPDT, COMEN01C, COPAUS0C, COPAUS2C, CSUTLDTC | poc-* (see phase 5) |
| 2 | COTRTLIC, CBTRN02C, CBACT02C | 2345 | batch, online | CBACT01C, CBPAUP0C, COTRTUPC | poc-* (see phase 5) |
| 3 | CBCUS01C | 130 | batch | CBACT02C | - |
| 4 | CBACT03C | 130 | batch | CBCUS01C | - |
| 5 | COBSWAIT | 13 | batch | CBACT03C, CBACT04C, CBSTM03A, CBTRN02C, COBTUPDT, MVSWAIT | - |

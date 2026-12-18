# Migration waves: CardDemo

**Status: PROPOSED.** After `modernize.mjs gate 2-graph` passes, the architecture lead approves with `node <kit>/runner/modernize.mjs approve 2-graph --by "Name, role"`.

Phases 3 to 7 carry two scopes in this run: `poc` (modules `app/app-vsam-mq` and `app/app-transaction-type-db2`, `--poc`) and the foundation scope `shared`. Waves below cover the whole export, as phases 0 to 2 must.

## Dynamic call/XCTL resolutions
| Caller | Variable | Resolved targets | Evidence (file:line) |
|---|---|---|---|
| COADM01C | CDEMO-ADMIN-OPT-PGMNAME (XCTL, navigation) | COUSR00C, COUSR01C, COUSR02C, COUSR03C, COTRTLIC, COTRTUPC | `app/cbl/COADM01C.cbl:146`; FILLER VALUE table `app/cpy/COADM02Y.cpy:29`, `:34`, `:39`, `:44`, `:49`, `:53` |
| COMEN01C | CDEMO-MENU-OPT-PGMNAME (XCTL, navigation) | COACTVWC, COACTUPC, COCRDLIC, COCRDSLC, COCRDUPC, COTRN00C, COTRN01C, COTRN02C, CORPT00C, COBIL00C, COPAUS0C | `app/cbl/COMEN01C.cbl:185`; FILLER VALUE table `app/cpy/COMEN02Y.cpy:28` to `app/cpy/COMEN02Y.cpy:89` |
| COTRTLIC, COTRTUPC and other online programs | CDEMO-TO-PROGRAM (XCTL, navigation) | Candidates from MOVE literals already in the inventory (e.g. COADM01C, COTRTUPC); no extra resolution needed | `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:620` |

The same resolutions are in `modernization/graph/dynamic_targets.json`. All are navigation (XCTL), so they become `navigation` boundaries of a scope, not ownership.

## Shared contracts (settle in phase 4 first)
| Copybook | Used by N programs | Becomes (record / table) |
|---|---|---|
| COCOM01Y | 21 | Session/COMMAREA record (facade state), not a table |
| COTTL01Y | 21 | Screen title constants |
| CSDAT01Y | 21 | Date/time work record (CobolDates) |
| CSMSG01Y | 21 | Message constants |
| CVACT03Y | 14 | CardXref record + `card_xref` table |
| CVACT01Y | 14 | Account record + `account` table (COACCT01 in POC reads it) |
| CSUSR01Y | 14 | User security record + `user_security` table |
| CVTRA05Y | 11 | Transaction record + `transaction` table |
| CVCUS01Y | 10 | Customer record + `customer` table |
| CVACT02Y | 10 | Card record + `card` table |
| CIPAUDTY | 8 | Pending authorization detail (IMS segment) - out of POC |
| CIPAUSMY | 7 | Pending authorization summary (IMS segment) - out of POC |
| CSMSG02Y | 7 | Abend message record |
| CVCRD01Y | 7 | Card work area |
| CSSTRPFY | 7 | PF-key mapping helper |
| IMSFUNCS | 3 | DL/I function codes - out of POC |
| PAUTBPCB | 3 | IMS PCB mask - out of POC |
| DCLTRTYP | 3 | TransactionType record + `transaction_type` table (POC) |

## First slice
- Scope: pilot = COBTUPDT run by job MNTTRDB2 (`app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:30`), inside scope `poc`. It goes through phases 3 to 7 and its post-wave review before the rest of `poc` (COTRTLIC, COTRTUPC, COACCT01, CODATE01).
- Why this slice: batch, 177 LOC, wave 0, one input file (53-byte records: action A/D/U/*, type, description, `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:1`) and one Db2 table (TRANSACTION_TYPE, `app/app-transaction-type-db2/ddl/TRNTYPE.ddl:1`), so it can be proved field by field. It is the only POC program whose legacy behaviour can be run here (Open-COBOL-ESQL on PostgreSQL); CICS and MQ programs cannot run, so their parity is not measured. Risk: Db2 SQLCODE differences under the emulator (recorded in phase 5).
- Parity cases: insert new type; update existing; delete existing; comment line `*`; invalid action code; insert duplicate key (SQLCODE -803 on Db2); update/delete of a missing key (+100); description at full 50 characters; empty file.

## Scheduler order
| Item | Jobs / programs | Decision | Evidence (file:line) |
|---|---|---|---|
| Driving scheduler | Control-M and CA-7 exports both present | Neither is confirmed as production (open question 1 in FINDINGS.md). Order is taken from both; MNTTRDB2 appears only in Control-M | `app/scheduler/CardDemo.controlm:27` |
| Next-cycle link (start-of-day job: CLOSEFIL) | OPENFIL -> CLOSEFIL | ignored for order; confirm the loop starts at CLOSEFIL (it closes CICS files before the batch window, which fits) | `app/scheduler/CardDemo.ca7:532` |
| Next-cycle link (start-of-day job: CLOSEFIL) | WAITSTEP -> CLOSEFIL | ignored for order; confirm the loop starts at CLOSEFIL (it closes CICS files before the batch window, which fits) | `app/scheduler/CardDemo.ca7:303` |
| Next-cycle link (start-of-day job: CLOSEFIL) | WAITSTEP -> CLOSEFIL | ignored for order; confirm the loop starts at CLOSEFIL (it closes CICS files before the batch window, which fits) | `app/scheduler/CardDemo.ca7:335` |
| Gap | job names longer than 8 characters, not valid CA-7 job names; their listing blocks and the triggers and requirements naming them are not rea | Read by hand: CLOSEFIL1/CLOSEFIL2 blocks only trigger the same daily jobs as CLOSEFIL; no POC program is affected. JOB INFORMATION lines carry no dependencies | `app/scheduler/CardDemo.ca7:216` |
| Gap | listing lines recognised but not interpreted: JOB INFORMATION x208 | Read by hand: CLOSEFIL1/CLOSEFIL2 blocks only trigger the same daily jobs as CLOSEFIL; no POC program is affected. JOB INFORMATION lines carry no dependencies | `app/scheduler/CardDemo.ca7:18` |
| Cross-folder merge (kit) | MNTTRDB2 -> CLOSEFIL (WEEKLY-TransactionTypesDBRefresh) makes CBACT01C, CBACT04C, CBSTM03A, CBPAUP0C look scheduled after COBTUPDT | Rejected for planning: the Control-M condition is scoped to the WEEKLY folder, and the daily CLOSEFIL (DAILY-TransactionBackup) does not wait for MNTTRDB2. Wave numbers are unaffected for the POC (COBTUPDT is wave 0) | `app/scheduler/CardDemo.controlm:33` |
| Order conflicts / unbroken cycles | none | - | `app/scheduler/CardDemo.ca7:532` |

## Technology handling
| Program | Product (kit support) | Wave | Treatment |
|---|---|---|---|
| COPAUS0C | IMS DB (partial) | 0 | Out of POC; DL/I calls read by hand when the authorization scope is defined |
| COPAUA0C | IMS DB (partial) | 0 | Out of POC; DL/I calls read by hand when the authorization scope is defined |
| COPAUA0C | IBM MQ (partial) | 0 | MQ calls become a `MessageQueue` adapter port; layouts read by hand; parity not measured (no queue manager here) |
| CBTRN03C | LE callable services (partial) | 0 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| COACCT01 | IBM MQ (partial) | 0 | MQ calls become a `MessageQueue` adapter port; layouts read by hand; parity not measured (no queue manager here) (POC) |
| CBTRN01C | LE callable services (partial) | 0 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| CODATE01 | IBM MQ (partial) | 0 | MQ calls become a `MessageQueue` adapter port; layouts read by hand; parity not measured (no queue manager here) (POC) |
| CBEXPORT | LE callable services (partial) | 0 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| CBIMPORT | LE callable services (partial) | 0 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| PAUDBLOD | IMS DB (partial) | 0 | Out of POC; DL/I calls read by hand when the authorization scope is defined |
| PAUDBUNL | IMS DB (partial) | 0 | Out of POC; DL/I calls read by hand when the authorization scope is defined |
| DBUNLDGS | IMS DB (partial) | 0 | Out of POC; DL/I calls read by hand when the authorization scope is defined |
| CSUTLDTC | LE callable services (partial) | 0 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| COBDATFT | Assembler (partial) | 0 | COBDATFT/MVSWAIT become small Java utilities, read by hand |
| MVSWAIT | Assembler (partial) | 0 | COBDATFT/MVSWAIT become small Java utilities, read by hand |
| CBSTM03A | LE callable services (partial) | 1 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| CBACT04C | LE callable services (partial) | 1 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| COPAUS1C | IMS DB (partial) | 1 | Out of POC; DL/I calls read by hand when the authorization scope is defined |
| CBACT01C | LE callable services (partial) | 1 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| CBPAUP0C | IMS DB (partial) | 1 | Out of POC; DL/I calls read by hand when the authorization scope is defined |
| CBTRN02C | LE callable services (partial) | 2 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| CBACT02C | LE callable services (partial) | 2 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| CBCUS01C | LE callable services (partial) | 3 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |
| CBACT03C | LE callable services (partial) | 4 | CEE3ABD -> exception with abend code; CEEDAYS -> CobolDates; hand-checked |

## Waves
| Wave | Programs | LOC | Runtime | Depends on (calls / schedule) | Parity cases |
|---|---|---|---|---|---|
| 0 | COPAUS0C | 792 | online | - | not measurable here (CICS/MQ) |
| 0 | COPAUA0C | 771 | online | - | not measurable here (CICS/MQ) |
| 0 | COADM01C, COMEN01C, COSGN00C (cycle) | 574 | online | - | not measurable here (CICS/MQ) |
| 0 | CBTRN03C | 545 | batch | - | batch file-in/file-out goldens when scoped |
| 0 | COUSR00C | 531 | online | - | not measurable here (CICS/MQ) |
| 0 | COTRN00C | 529 | online | - | not measurable here (CICS/MQ) |
| 0 | COACCT01 | 500 | online | - | not measurable here (CICS/MQ) |
| 0 | COBIL00C | 420 | online | - | not measurable here (CICS/MQ) |
| 0 | CBTRN01C | 415 | batch | - | batch file-in/file-out goldens when scoped |
| 0 | CODATE01 | 409 | online | - | not measurable here (CICS/MQ) |
| 0 | CBEXPORT | 396 | batch | - | batch file-in/file-out goldens when scoped |
| 0 | CBIMPORT | 337 | batch | - | batch file-in/file-out goldens when scoped |
| 0 | COUSR02C | 303 | online | - | not measurable here (CICS/MQ) |
| 0 | COUSR03C | 251 | online | - | not measurable here (CICS/MQ) |
| 0 | PAUDBLOD | 251 | batch | - | batch file-in/file-out goldens when scoped |
| 0 | COTRN01C | 231 | online | - | not measurable here (CICS/MQ) |
| 0 | PAUDBUNL | 207 | batch | - | batch file-in/file-out goldens when scoped |
| 0 | COPAUS2C | 201 | online | - | not measurable here (CICS/MQ) |
| 0 | COUSR01C | 198 | online | - | not measurable here (CICS/MQ) |
| 0 | DBUNLDGS | 198 | batch | - | batch file-in/file-out goldens when scoped |
| 0 | COBTUPDT | 177 | batch | - | see First slice |
| 0 | CBSTM03B | 162 | batch | - | batch file-in/file-out goldens when scoped |
| 0 | CSUTLDTC | 114 | batch | - | batch file-in/file-out goldens when scoped |
| 0 | COBDATFT | 61 | batch | - | batch file-in/file-out goldens when scoped |
| 0 | MVSWAIT | 14 | batch | - | batch file-in/file-out goldens when scoped |
| 1 | COACTUPC | 3368 | online | COMEN01C | not measurable here (CICS/MQ) |
| 1 | COTRTUPC | 1241 | online | COADM01C | not measurable here (CICS/MQ) |
| 1 | COCRDUPC | 1194 | online | COMEN01C | not measurable here (CICS/MQ) |
| 1 | COCRDLIC | 1093 | online | COMEN01C | not measurable here (CICS/MQ) |
| 1 | CBSTM03A | 784 | batch | CBSTM03B, after COBTUPDT | batch file-in/file-out goldens when scoped |
| 1 | COACTVWC | 703 | online | COMEN01C | not measurable here (CICS/MQ) |
| 1 | COCRDSLC | 642 | online | COMEN01C | not measurable here (CICS/MQ) |
| 1 | COTRN02C | 614 | online | CSUTLDTC | not measurable here (CICS/MQ) |
| 1 | CBACT04C | 552 | batch | after COBTUPDT | batch file-in/file-out goldens when scoped |
| 1 | CORPT00C | 498 | online | CSUTLDTC | not measurable here (CICS/MQ) |
| 1 | COPAUS1C | 461 | online | COPAUS0C, COPAUS2C | not measurable here (CICS/MQ) |
| 1 | CBACT01C | 358 | batch | COBDATFT, after COBTUPDT | batch file-in/file-out goldens when scoped |
| 1 | CBPAUP0C | 266 | batch | after COBTUPDT | batch file-in/file-out goldens when scoped |
| 2 | COTRTLIC | 1597 | online | COTRTUPC | not measurable here (CICS/MQ) |
| 2 | CBTRN02C | 619 | batch | after CBPAUP0C | batch file-in/file-out goldens when scoped |
| 2 | CBACT02C | 129 | batch | after CBACT01C | batch file-in/file-out goldens when scoped |
| 3 | CBCUS01C | 130 | batch | after CBACT02C | batch file-in/file-out goldens when scoped |
| 4 | CBACT03C | 130 | batch | after CBCUS01C | batch file-in/file-out goldens when scoped |
| 5 | COBSWAIT | 13 | batch | MVSWAIT, after CBACT03C, after CBACT04C, after CBSTM03A, after CBTRN02C, after COBTUPDT | batch file-in/file-out goldens when scoped |

COADM01C, COMEN01C and COSGN00C form a navigation cycle (sign-on -> menus) and migrate together.

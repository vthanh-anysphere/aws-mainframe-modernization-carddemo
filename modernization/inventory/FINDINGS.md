# Inventory findings: AWS CardDemo (fork)

_Phase 1. Interprets `inventory.json` (facts) and adds judgment. Every table row cites at least one physical `file:line`. `tools/inventory_gate.py` checks the sections, the citations, and that every item in the "must explain" lists of `INVENTORY.md` is named here. No external knowledge sources were used (`knowledge-sources.json`: none, by instruction); the code is the only source._

## Summary
- Programs: 46 (batch 21, online 25). Code LOC: COBOL 22,904, PL/I 0, Assembler 75.
- Entry points: CICS transactions 25 (24 with source), batch jobs 46, scheduled jobs 30 (CA-7 and Control-M), MQ/TD triggers 3 (MQ-triggered CICS programs COACCT01, CODATE01, COPAUA0C).
- Data stores: Db2 tables 3, VSAM clusters 15 (+3 AIX), GDG bases 10, IMS databases 4 DBDs, MQ queues 3 named in code (0 defined), sequential datasets per `xref.datasets`.

## Technology profile
_From `INVENTORY.md` "Technology profile". Every gap below is named with its meaning and owner._

| Category | Product | Kit support | Gap and plan | Evidence |
|---|---|---|---|---|
| Batch job control | z/OS JCL | deep | None. | `app/jcl/POSTTRAN.jcl:1` |
| Batch job control | TSO batch | partial | IKJEFT01 steps: DSN RUN/BIND parsed; other TSO commands are read by hand. In POC scope only MNTTRDB2 (DSN RUN COBTUPDT) and TRANEXTR; both are covered by the parsed part. Owner: migration team. | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:21`, `app/app-transaction-type-db2/jcl/CREADB21.jcl:40` |
| Job schedulers | Control-M | deep | None; note it and CA-7 both define CLOSEFIL/WAITSTEP/OPENFIL, so two schedulers overlap (open question OQ-1-3). | `app/scheduler/CardDemo.controlm:4` |
| Job schedulers | CA-7 | partial | SCHID calendars and dataset requirements are not resolved, and CLOSEFIL1/CLOSEFIL2 are not read (parse gap below). Read by hand when ordering batch waves; scheduling owner decides which scheduler is authoritative. | `app/scheduler/CardDemo.ca7:1`, `app/scheduler/CardDemo.ca7:216` |
| Online transaction monitors | CICS | deep | CSD/BMS parsed; CICS runtime behaviour (pseudo-conversation, COMMAREA, HANDLE) is reproduced by hand in phase 6 via a facade. No CICS runtime here, so online parity is not measurable off-host. | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:25` |
| Data stores | Db2 | deep | None for DDL; embedded-SQL goldens need an SQL precompiler off-host (Open-COBOL-ESQL), whose behaviour differs from Db2. | `app/app-transaction-type-db2/ddl/TRNTYPE.ddl:1` |
| Data stores | IMS DB | partial | SSAs not decoded; read by hand. Only the authorization app uses IMS; it is out of the POC scope (scoping decision, architecture lead). | `app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl:223` |
| Data stores | VSAM | deep | None. | `app/catlg/LISTCAT.txt:22` |
| Data stores | Sequential and GDG | deep | None. | `app/jcl/DEFGDGB.jcl:1` |
| Messaging and file transfer | IBM MQ | partial | Message layouts are not mapped and CMQ* copybooks are not in the export. COACCT01/CODATE01 message layouts are read by hand in phase 3; MQ constants are not invented (left as named placeholders). No MQ runtime here: not measurable. Owner: integration team for queue definitions. | `app/app-vsam-mq/cbl/COACCT01.cbl:233`, `app/app-vsam-mq/cbl/CODATE01.cbl:182` |
| Messaging and file transfer | FTP | detected | FTPJCLS transfer commands are not parsed; read by hand if FTPJCLS enters a scope. Out of POC scope. | `app/jcl/FTPJCL.JCL:30` |
| Languages and 4GLs | COBOL | deep | None. | `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:1` |
| Languages and 4GLs | Assembler | partial | COBDATFT and MVSWAIT logic is not parsed; read by hand when a scope needs them (MVSWAIT via COBSWAIT/WAITSTEP). Out of POC scope. | `app/asm/COBDATFT.asm:17`, `app/asm/MVSWAIT.asm:17` |
| Utilities | PGM=SORT | partial | Control cards parsed; DFSORT vs SyncSort not determinable (see below). Out of POC scope. | `app/jcl/COMBTRAN.jcl:22` |
| Utilities | IDCAMS | deep | None. | `app/jcl/ACCTFILE.jcl:22` |
| Utilities | IEBGENER | deep | None. | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:31` |
| Utilities | IEFBR14 | deep | None. | `app/app-transaction-type-db2/jcl/CREADB21.jcl:64` |
| Utilities | SDSF | detected | SDSF steps in CLOSEFIL/OPENFIL/CARDFILE issue CICS file open/close commands; statements not parsed, read by hand for cutover (phase 8). Operations owns. | `app/jcl/CLOSEFIL.jcl:22`, `app/jcl/CARDFILE.jcl:22` |
| Security | none detected | - | Security product not determinable (below). | `app/csd/CARDDEMO.CSD:1` |
| Compiler and runtime | LE callable services | partial | CEE* calls (date services via CSUTLDTC) are reproduced by hand; none are in the POC programs. | `app/cbl/CBACT01C.cbl:410` |

Not determinable from the export:
- **JES flavour:** no JES2/JES3 control statements in any JCL. Open question OQ-1-1 for operations. Not needed for the POC.
- **Sort product:** PGM=SORT only; DFSORT vs SyncSort unknown (OQ-1-2, systems programmers). Not in POC scope.
- **Security product:** no RACF/ACF2/Top Secret statements; COSGN00C checks USRSEC itself. Ask security administration (OQ-1-4).

## Classified unknown members
| File | Class | Evidence |
|---|---|---|
| acctdata.txt | Sample data: ASCII account records, CVACT01Y layout (300 bytes, zoned signed balances like `00000001940{`) | `app/data/ASCII/acctdata.txt:1` |
| carddata.txt | Sample data: ASCII card records, CVACT02Y layout | `app/data/ASCII/carddata.txt:1` |
| cardxref.txt | Sample data: ASCII card cross-reference records, CVACT03Y layout | `app/data/ASCII/cardxref.txt:1` |
| custdata.txt | Sample data: ASCII customer records, CVCUS01Y layout | `app/data/ASCII/custdata.txt:1` |
| dailytran.txt | Sample data: ASCII daily transaction records, CVTRA06Y layout | `app/data/ASCII/dailytran.txt:1` |
| discgrp.txt | Sample data: ASCII disclosure group records, CVTRA02Y layout | `app/data/ASCII/discgrp.txt:1` |
| tcatbal.txt | Sample data: ASCII transaction category balance records, CVTRA01Y layout | `app/data/ASCII/tcatbal.txt:1` |
| trancatg.txt | Sample data: ASCII transaction category records, CVTRA04Y layout | `app/data/ASCII/trancatg.txt:1` |
| trantype.txt | Sample data: ASCII transaction type records (2-digit type, 50-byte description), CVTRA03Y layout; the VSAM source of the Db2 TRANSACTION_TYPE seed | `app/data/ASCII/trantype.txt:1` |
| AWS.M2.CARDDEMO.DALYTRAN.PS.INIT | Sample data: one record of binary zeros (initialisation record for the daily transaction file) | `app/data/EBCDIC/AWS.M2.CARDDEMO.DALYTRAN.PS.INIT:1` |

## Parse gaps
| File | What it is | Matters? | Evidence |
|---|---|---|---|
| CardDemo.ca7 (job names CLOSEFIL1, CLOSEFIL2) | CA-7 LJOB listing: CLOSEFIL triggers CLOSEFIL1 (SCHID 031) and CLOSEFIL2 (SCHID 032). Names are 9 characters, not valid CA-7/JCL job names, so the tool skips their blocks. | Yes for batch ordering after CLOSEFIL; no for the POC (MNTTRDB2/online programs). OQ-1-5: are these alias entries for CLOSEFIL variants? | `app/scheduler/CardDemo.ca7:216`, `app/scheduler/CardDemo.ca7:217` |
| CardDemo.ca7 (JOB INFORMATION x208) | Listing header/attribute lines (class, region, lateness counters) recognised but not interpreted | No: operational metadata only | `app/scheduler/CardDemo.ca7:210` |

## Unresolved references
| Reference | Type (missing / vendor / generated / dynamic) | Referenced from | Action / owner |
|---|---|---|---|
| CDEMO-ADMIN-OPT-PGMNAME | dynamic | `EXEC CICS XCTL PROGRAM(CDEMO-ADMIN-OPT-PGMNAME(WS-OPTION))` in COADM01C; table in COADM02Y | Targets are the admin-menu option table values; resolve in phase 2 from COADM02Y's VALUE clauses. Owner: migration team. `app/cbl/COADM01C.cbl:146`, `app/cpy/COADM02Y.cpy:59` |
| CDEMO-MENU-OPT-PGMNAME | dynamic | `XCTL PROGRAM(CDEMO-MENU-OPT-PGMNAME(WS-OPTION))` in COMEN01C; table in COMEN02Y | Same, from COMEN02Y. `app/cbl/COMEN01C.cbl:185`, `app/cpy/COMEN02Y.cpy:97` |
| CDEMO-TO-PROGRAM | dynamic | XCTL in COADM01C, COMEN01C and the POC programs COTRTLIC/COTRTUPC (return navigation) | Values are set from COMMAREA before XCTL; the POC's return target is the admin menu COADM01C, handled as a boundary in the scope. `app/cbl/COADM01C.cbl:169` |
| CMQGMOV, CMQMDV, CMQODV, CMQPMOV, CMQTML, CMQV | vendor (IBM MQ) | COACCT01, CODATE01, COPAUA0C | Not in export; MQ constants must not be invented. Ask the MQ administrators for the installed copybooks. `app/app-vsam-mq/cbl/COACCT01.cbl:233` |
| DFHAID, DFHBMSCA | vendor (CICS) | 21 online programs | System copybooks; the facade maps AID keys and attributes by name. `app/app-transaction-type-db2/cbl/COTRTUPC.cbl:1` |

## Programs referenced but missing
| Program | Referenced by | Likely cause | Action / owner |
|---|---|---|---|
| COCRDSEC | Transaction CDV1 and DEFINE PROGRAM in the CSD | Source not in the export (a card-security or developer utility transaction) | Ask the application owner whether CDV1 is live; out of POC scope. `app/csd/CARDDEMO.CSD:388`, `app/csd/CARDDEMO.CSD:211` |

## Programs with no inbound reference
| Program | Evidence searched | Verdict |
|---|---|---|
| CBTRN01C | No JCL step, CSD entry, CALL/LINK/XCTL or scheduler job names it; `grep -rn CBTRN01C app` finds only its own source. Its DISPLAY says it validates the daily transaction file. | Probably an earlier version of the daily posting step superseded by CBTRN02C (POSTTRAN); not declared dead until operations confirms no ad-hoc job runs it (OQ-1-6). `app/cbl/CBTRN01C.cbl:23`, `app/cbl/CBTRN01C.cbl:156` |

## Online entry points
| Transid | Program | Mapsets | Files / queues | Source |
|---|---|---|---|---|
| CTLI | COTRTLIC | COTRTLI | Db2 TRANSACTION_TYPE (list, update, delete) | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:25` |
| CTTU | COTRTUPC | COTRTUP | Db2 TRANSACTION_TYPE (read, insert, update) | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:35` |
| CDRA | COACCT01 | none (MQ-triggered) | ACCTDAT (AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS); MQ input from trigger, CARD.DEMO.REPLY.ACCT, CARD.DEMO.ERROR | `app/app-vsam-mq/csd/CRDDEMOM.csd:17`, `app/app-vsam-mq/cbl/COACCT01.cbl:116` |
| CDRD | CODATE01 | none (MQ-triggered) | MQ input from trigger, CARD.DEMO.REPLY.DATE, CARD.DEMO.ERROR | `app/app-vsam-mq/csd/CRDDEMOM.csd:27` |
| CC00 | COSGN00C | COSGN00 | USRSEC | `app/csd/CARDDEMO.CSD:378` |
| CA00 | COADM01C | COADM01 | none | `app/csd/CARDDEMO.CSD:327` |
| CM00 | COMEN01C | COMEN01 | none | `app/csd/CARDDEMO.CSD:399` |
| CP00 / CPVS / CPVD | COPAUA0C / COPAUS0C / COPAUS1C | -, COPAU00, COPAU01 | ACCTDAT, CUSTDAT, CCXREF, CXACAIX; IMS DBPAUTP0; MQ | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:39` |
| Other core transactions (CAUP, CAVW, CB00, CCDL, CCLI, CCUP, CR00, CT00-CT02, CU00-CU03) | see INVENTORY.md "CICS transactions" | per INVENTORY.md | per INVENTORY.md | `app/csd/CARDDEMO.CSD:306` |

## Batch jobs and schedule
| Job | Programs | Utilities / control cards | Runs after | Source |
|---|---|---|---|---|
| MNTTRDB2 | COBTUPDT via IKJEFT01 `DSN SYSTEM(DAZ1) RUN PROGRAM(COBTUPDT) PLAN(CARDDEMO)` | TSO batch | Control-M: no predecessor; it is a predecessor of CLOSEFIL and TRANEXTR | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:21`, `app/scheduler/CardDemo.controlm:27` |
| TRANEXTR | DSNTIAUL unload of TRANSACTION_TYPE and TRANSACTION_TYPE_CATEGORY, IEBGENER copies to TRANTYPE.PS / TRANCATG.PS | TSO batch, IEBGENER | Control-M: MNTTRDB2 | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:1`, `app/scheduler/CardDemo.controlm:58` |
| CREADB2 | DSNTEP4, DSNTIAD (create database objects, load) | TSO batch | not scheduled (setup job) | `app/app-transaction-type-db2/jcl/CREADB21.jcl:1` |
| CLOSEFIL | SDSF commands closing CICS files | SDSF | CA-7: MNTTRDB2, OPENFIL, WAITSTEP | `app/jcl/CLOSEFIL.jcl:1`, `app/scheduler/CardDemo.ca7:18` |
| POSTTRAN | CBTRN02C | - | CA-7: CBPAUP0J | `app/jcl/POSTTRAN.jcl:1`, `app/scheduler/CardDemo.ca7:72` |
| Others | see INVENTORY.md "Batch jobs" and "Scheduler" | | | `app/jcl/INTCALC.jcl:1` |

## Data stores and users
| Store | Type | Definition | Programs (read/write) | Jobs |
|---|---|---|---|---|
| TRANSACTION_TYPE | Db2 table (TR_TYPE CHAR(2) PK, TR_DESCRIPTION VARCHAR(50)) | `app/app-transaction-type-db2/ddl/TRNTYPE.ddl:1` | COBTUPDT (insert/update/delete), COTRTLIC (read, update, delete), COTRTUPC (read, insert, update) | CREADB2 (create/load), TRANEXTR (unload), MNTTRDB2 |
| TRANSACTION_TYPE_CATEGORY | Db2 table (FK to TRANSACTION_TYPE) | `app/app-transaction-type-db2/ddl/TRNTYCAT.ddl:1` | none in COBOL; its FK blocks deletes from COTRTLIC | CREADB2, TRANEXTR (unload) |
| AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS | VSAM KSDS key 11 at 0, 300 bytes | `app/catlg/LISTCAT.txt:22` | COACCT01 (read via CICS ACCTDAT), core account programs | ACCTFILE, CBEXPORT, READACCT |
| CARD.DEMO.REPLY.ACCT / CARD.DEMO.REPLY.DATE / CARD.DEMO.ERROR | MQ queues (not defined in export) | `app/app-vsam-mq/cbl/COACCT01.cbl:267` | COACCT01, CODATE01 (put) | - |
| INPFILE | Sequential, fixed 53-byte records | `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:31` | COBTUPDT (read) | MNTTRDB2 |
| Other VSAM/GDG/IMS stores | see INVENTORY.md | `app/catlg/LISTCAT.txt:164` | per INVENTORY.md | per INVENTORY.md |

## Shared copybooks
| Copybook | Programs | Files / datasets it describes | Source |
|---|---|---|---|
| CVACT01Y | 14 programs incl. COACCT01 | ACCTDATA KSDS, ACCTDATA.IMPORT | `app/cpy/CVACT01Y.cpy:1` |
| DCLTRTYP | COBTUPDT, COTRTLIC, COTRTUPC | Db2 TRANSACTION_TYPE host variables | `app/app-transaction-type-db2/dcl/DCLTRTYP.dcl:28` |
| COCOM01Y | 21 online programs | CICS COMMAREA (CARDDEMO-COMMAREA) | `app/cpy/COCOM01Y.cpy:1` |
| CSMSG01Y, CSDAT01Y, COTTL01Y | 21 online programs | Messages, date fields, titles | `app/cpy/CSMSG01Y.cpy:1` |
| CSDB2RPY, CSDB2RWY | COTRTLIC, COTRTUPC | Db2 error-message work areas | `app/app-transaction-type-db2/cpy/CSDB2RPY.cpy:1` |

## Build and runtime options
| Option set | Applies to | Behaviour impact | Source |
|---|---|---|---|
| None in export | all programs | No CBL/PROCESS statements, compile JCL or LE options are in the export, so TRUNC, ARITH, NUMPROC and DYNAM are unknown (OQ-1-7). The POC's arithmetic is integer and small, so TRUNC(STD/BIN) does not change any result in scope. Bind: PLAN(CARDDEMO) only. | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:30` |

## Programs by complexity
| Program | Runtime | LOC | Complexity | Why |
|---|---|---|---|---|
| COTRTLIC | online (CICS, Db2) | 1597 | High | Paged browse with cursors, 28 GO TO, 12 REDEFINES, update and delete with confirmation. `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:1` |
| COTRTUPC | online (CICS, Db2) | 1241 | High | Multi-state add/update flow with 23 GO TO. `app/app-transaction-type-db2/cbl/COTRTUPC.cbl:1` |
| COACCT01 | online (CICS, MQ, VSAM) | 500 | Medium | MQ trigger loop, VSAM read, reply/error queues. `app/app-vsam-mq/cbl/COACCT01.cbl:1` |
| CODATE01 | online (CICS, MQ) | 409 | Medium | MQ trigger loop, ASKTIME/FORMATTIME reply. `app/app-vsam-mq/cbl/CODATE01.cbl:1` |
| COBTUPDT | batch (Db2) | 177 | Low | Sequential read, one SQL statement per record by action code. `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:1` |
| COACTUPC | online | 3368 | High | Largest program, 51 GO TO, 43 REDEFINES. `app/cbl/COACTUPC.cbl:1` |
| CBSTM03A | batch | 784 | High | ALTER (4) and GO TO. `app/cbl/CBSTM03A.CBL:1` |

## Open questions
- OQ-0-1: EBCDIC code page of the `.PS` exports (CP037 or CP1047).
- OQ-0-2: LRECL of the cataloged INPFILE dataset on the host.
- OQ-1-1: JES2 or JES3.
- OQ-1-2: DFSORT or SyncSort.
- OQ-1-3: Which scheduler is authoritative: CA-7 and Control-M both define CLOSEFIL/WAITSTEP/OPENFIL with different predecessors (`app/scheduler/CardDemo.ca7:18`, `app/scheduler/CardDemo.controlm:33`).
- OQ-1-4: Security product.
- OQ-1-5: CLOSEFIL1/CLOSEFIL2 in the CA-7 listing.
- OQ-1-6: Is CBTRN01C run by any ad-hoc job?
- OQ-1-7: Compiler options (TRUNC, ARITH, NUMPROC).

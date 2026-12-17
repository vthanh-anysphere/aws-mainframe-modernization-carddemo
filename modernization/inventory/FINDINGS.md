# Inventory findings: CardDemo

_Phase 1. Interprets `inventory.json` (facts) and adds judgment. Every table row cites at least one physical `file:line`. Kit `34752e0`, round 4 run. No external knowledge sources (recorded with `knowledge.py init --none`), so every statement below comes from the code in `app/`._

## Summary
- Programs: 46 (batch 21, online 25). Code LOC: COBOL 22,904, PL/I 0, Assembler 75.
- Entry points: CICS transactions 25 (24 with a program in the export), batch jobs 46 JCL jobs (48 counting the 2 PROCs), scheduled jobs 30 rows across CA-7 and Control-M, MQ/TD triggers 3 MQ-triggered programs (COACCT01, CODATE01, COPAUA0C) and 1 TD queue (JOBS).
- Data stores: Db2 tables 3, VSAM clusters 15 (+3 AIX), GDG bases 10, IMS databases 4 DBDs (1 HIDAM + its index, 2 GSAM), MQ queues 3 literal names plus run-time trigger queues, sequential datasets: the remaining entries of the 92 cross-referenced datasets.

## Technology profile
JES flavour, sort product and security product are not determinable from the export; each is an open question below.

| Category | Product | Kit support | Gap and plan | Evidence |
|---|---|---|---|---|
| Batch job control | z/OS JCL | deep | none | `app/jcl/POSTTRAN.jcl:1` |
| Batch job control | TSO batch | partial | Only DSN RUN / BIND are parsed. CREADB2 and TRANEXTR also run DSNTEP4/DSNTIAD/DSNTIAUL; their SYSIN SQL is read by hand in phase 4. Owner: data owner. | `app/app-transaction-type-db2/jcl/CREADB21.jcl:40` |
| Job schedulers | Control-M | deep | none | `app/scheduler/CardDemo.controlm:4` |
| Job schedulers | CA-7 | partial | LJOB listing: CLOSEFIL1/CLOSEFIL2 (9-character names) and 208 JOB INFORMATION lines are not interpreted. Read by hand in phase 2 for ordering; operations confirms which scheduler is live. | `app/scheduler/CardDemo.ca7:216` |
| Online transaction monitors | CICS | deep | none (no CICS runtime here, so online parity is not measurable; see readiness) | `app/csd/CARDDEMO.CSD:306` |
| Data stores | Db2 | deep | none | `app/app-transaction-type-db2/ddl/TRNTYPE.ddl:1` |
| Data stores | IMS DB | partial | SSAs not decoded; the authorization module's DL/I calls are read by hand in phase 3. Specialist review needed before that module is scoped. | `app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl:223` |
| Data stores | VSAM | deep | none | `app/catlg/LISTCAT.txt:22` |
| Data stores | Sequential and GDG | deep | none | `app/jcl/DEFGDGB.jcl:24` |
| Messaging and file transfer | IBM MQ | partial | Queue names come from trigger messages at run time; message layouts are read by hand in phase 3; MQ is a port in the target. Owner: integration lead. | `app/app-vsam-mq/cbl/COACCT01.cbl:233` |
| Messaging and file transfer | FTP | detected | FTP commands not parsed; read FTPJCLS by hand if it is ever scoped (it is operational, not business logic). | `app/jcl/FTPJCL.JCL:30` |
| Languages and 4GLs | COBOL | deep | none | `app/cbl/CBTRN01C.cbl:23` |
| Languages and 4GLs | Assembler | partial | COBDATFT (date formatting called by CBACT01C) and MVSWAIT logic read by hand; reimplement in Java with tests. | `app/asm/COBDATFT.asm:17` |
| Utilities | PGM=SORT | partial | DFSORT vs SyncSort not determinable; control cards are parsed. Ask the systems programmers. | `app/jcl/COMBTRAN.jcl:22` |
| Utilities | IDCAMS | deep | none | `app/jcl/ACCTFILE.jcl:22` |
| Utilities | IEBGENER | deep | none | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:31` |
| Utilities | IEFBR14 | deep | none | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:7` |
| Utilities | SDSF | detected | Used to close/open CICS files around batch (CLOSEFIL/OPENFIL); becomes an operational step, not code. | `app/jcl/CARDFILE.jcl:22` |
| Compiler and runtime | LE callable services | partial | CEE3ABD (abend) and date services must be reproduced by hand; abend maps to a non-zero exit in Java. | `app/cbl/CBACT01C.cbl:410` |

## Classified unknown members
| File | Class | Evidence |
|---|---|---|
| `app/data/ASCII/acctdata.txt` | Seed data: ASCII copy of the account file (CVACT01Y layout, 300-byte records) | `app/data/ASCII/acctdata.txt:1` |
| `app/data/ASCII/carddata.txt` | Seed data: card file (CVACT02Y) | `app/data/ASCII/carddata.txt:1` |
| `app/data/ASCII/cardxref.txt` | Seed data: card-account cross-reference (CVACT03Y) | `app/data/ASCII/cardxref.txt:1` |
| `app/data/ASCII/custdata.txt` | Seed data: customer file (CVCUS01Y) | `app/data/ASCII/custdata.txt:1` |
| `app/data/ASCII/dailytran.txt` | Seed data: daily transactions input to POSTTRAN (CVTRA06Y) | `app/data/ASCII/dailytran.txt:1` |
| `app/data/ASCII/discgrp.txt` | Seed data: disclosure groups (interest rates) | `app/data/ASCII/discgrp.txt:1` |
| `app/data/ASCII/tcatbal.txt` | Seed data: transaction category balances | `app/data/ASCII/tcatbal.txt:1` |
| `app/data/ASCII/trancatg.txt` | Seed data: transaction categories | `app/data/ASCII/trancatg.txt:1` |
| `app/data/ASCII/trantype.txt` | Seed data: transaction types (2-byte code + 50-byte description + flag) | `app/data/ASCII/trantype.txt:1` |
| `app/data/EBCDIC/AWS.M2.CARDDEMO.DALYTRAN.PS.INIT` | Seed data: one blank record used to initialise the daily transaction file | `app/data/EBCDIC/AWS.M2.CARDDEMO.DALYTRAN.PS.INIT:1` |

## Parse gaps
| File | What it is | Matters? | Evidence |
|---|---|---|---|
| `app/scheduler/CardDemo.ca7` (CLOSEFIL1, CLOSEFIL2) | CA-7 LJOB blocks for two 9-character job names triggered by CLOSEFIL. Not valid CA-7 names, so probably edited sample data. | Low: no JCL member exists for either; they are not part of the Control-M flow. Recorded as an open question. | `app/scheduler/CardDemo.ca7:216` |
| `app/scheduler/CardDemo.ca7` (JOB INFORMATION x208) | The per-job statistics block of each LJOB listing (class, region, run counts, last run). | No: operational history, not dependencies. | `app/scheduler/CardDemo.ca7:26` |

## Unresolved references
| Reference | Type (missing / vendor / generated / dynamic) | Referenced from | Action / owner |
|---|---|---|---|
| CDEMO-ADMIN-OPT-PGMNAME | dynamic | COADM01C XCTL through the admin menu table `app/cpy/COADM02Y.cpy:29` | Resolve in phase 2 from the FILLER VALUE table; owner: architecture lead |
| CDEMO-MENU-OPT-PGMNAME | dynamic | COMEN01C XCTL through the user menu table `app/cbl/COMEN01C.cbl:185` | Resolve in phase 2 from `app/cpy/COMEN02Y.cpy`; owner: architecture lead |
| DFHAID, DFHBMSCA, CMQ* copybooks | vendor | 21 CICS programs; COACCT01 `app/app-vsam-mq/cbl/COACCT01.cbl:233` | IBM-supplied; not needed for Java, needed only to compile the legacy |

## Programs referenced but missing
| Program | Referenced by | Likely cause | Action / owner |
|---|---|---|---|
| COCRDSEC | CICS transaction CDV1 and DEFINE PROGRAM `app/csd/CARDDEMO.CSD:388`, `app/csd/CARDDEMO.CSD:211` | Defined in the CSD but never shipped in the sample (no source, no XCTL to it in any program) | Ask the application owner whether CDV1 is live; out of the POC scope |

## Programs with no inbound reference
| Program | Evidence searched | Verdict |
|---|---|---|
| CBTRN01C | No JCL step, CSD entry, CALL/XCTL, or scheduler entry names it; POSTTRAN runs CBTRN02C (`app/jcl/POSTTRAN.jcl:1`). It reads the daily transaction file and validates against the cross-reference (`app/cbl/CBTRN01C.cbl:29`). | Likely superseded by CBTRN02C; keep as candidate dead code, confirm with operations |

## Online entry points
| Transid | Program | Mapsets | Files / queues | Source |
|---|---|---|---|---|
| CC00 | COSGN00C | COSGN00 | USRSEC | `app/csd/CARDDEMO.CSD:378` |
| CM00 | COMEN01C | COMEN01 | - | `app/csd/CARDDEMO.CSD:399` |
| CA00 | COADM01C | COADM01 | - | `app/csd/CARDDEMO.CSD:327` |
| CAVW | COACTVWC | COACTVW | ACCTDAT, CUSTDAT, CXACAIX | `app/csd/CARDDEMO.CSD:317` |
| CAUP | COACTUPC | COACTUP | ACCTDAT, CUSTDAT, CXACAIX | `app/csd/CARDDEMO.CSD:306` |
| CB00 | COBIL00C | COBIL00 | ACCTDAT, CXACAIX, TRANSACT | `app/csd/CARDDEMO.CSD:337` |
| CCDL | COCRDSLC | COCRDSL | CARDAIX, CARDDAT | `app/csd/CARDDEMO.CSD:347` |
| CCLI | COCRDLIC | COCRDLI | CARDDAT | `app/csd/CARDDEMO.CSD:357` |
| CCUP | COCRDUPC | COCRDUP | CARDDAT | `app/csd/CARDDEMO.CSD:367` |
| CDV1 | COCRDSEC (missing) | - | - | `app/csd/CARDDEMO.CSD:388` |
| CR00 | CORPT00C | CORPT00 | TD queue JOBS (submits report job) | `app/csd/CARDDEMO.CSD:409` |
| CT00 | COTRN00C | COTRN00 | TRANSACT | `app/csd/CARDDEMO.CSD:419` |
| CT01 | COTRN01C | COTRN01 | TRANSACT | `app/csd/CARDDEMO.CSD:429` |
| CT02 | COTRN02C | COTRN02 | CCXREF, CXACAIX, TRANSACT | `app/csd/CARDDEMO.CSD:439` |
| CU00-CU03 | COUSR00C-COUSR03C | COUSR00-03 | USRSEC | `app/csd/CARDDEMO.CSD:449` |
| CTLI | COTRTLIC | COTRTLI | Db2 TRANSACTION_TYPE | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:25` |
| CTTU | COTRTUPC | COTRTUP | Db2 TRANSACTION_TYPE | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:35` |
| CDRA | COACCT01 | - (MQ-triggered) | ACCTDAT, MQ reply/error queues | `app/app-vsam-mq/csd/CRDDEMOM.csd:17` |
| CDRD | CODATE01 | - (MQ-triggered) | MQ reply/error queues | `app/app-vsam-mq/csd/CRDDEMOM.csd:27` |
| CP00 | COPAUA0C | - (MQ-triggered) | ACCTDAT, CCXREF, CUSTDAT, IMS PAUT, TD CSSL | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:59` |
| CPVS | COPAUS0C | COPAU00 | ACCTDAT, CUSTDAT, CXACAIX, IMS | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:49` |
| CPVD | COPAUS1C | COPAU01 | IMS | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:39` |

## Batch jobs and schedule
| Job | Programs | Utilities / control cards | Runs after | Source |
|---|---|---|---|---|
| POSTTRAN | CBTRN02C | - | CBPAUP0J (CA-7) | `app/jcl/POSTTRAN.jcl:1`, `app/scheduler/CardDemo.ca7:72` |
| INTCALC | CBACT04C | - | CLOSEFIL (Control-M) | `app/jcl/INTCALC.jcl:1`, `app/scheduler/CardDemo.controlm:69` |
| COMBTRAN | - | SORT, IDCAMS REPRO | INTCALC | `app/jcl/COMBTRAN.jcl:22`, `app/scheduler/CardDemo.controlm:75` |
| CREASTMT | CBSTM03A (+CBSTM03B) | SORT, IDCAMS | CLOSEFIL | `app/jcl/CREASTMT.JCL:1`, `app/scheduler/CardDemo.ca7:470` |
| TRANREPT | CBTRN03C | SORT, IDCAMS | not scheduled | `app/jcl/TRANREPT.jcl:1` |
| MNTTRDB2 | COBTUPDT via IKJEFT01 DSN RUN | TSO | start of Control-M flow | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:1`, `app/scheduler/CardDemo.controlm:27` |
| TRANEXTR | DSNTIAUL unload | IEBGENER, TSO | MNTTRDB2 | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:1`, `app/scheduler/CardDemo.controlm:58` |
| CREADB2 | DSNTEP4, DSNTIAD | TSO, IEFBR14 | not scheduled (setup) | `app/app-transaction-type-db2/jcl/CREADB21.jcl:1` |
| CBPAUP0J | CBPAUP0C (IMS BMP, PSB PSBPAUTB) | DFSRRC00 | CLOSEFIL | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:24`, `app/scheduler/CardDemo.ca7:45` |
| CLOSEFIL / OPENFIL | - | SDSF (CEMT close/open CICS files) | WAITSTEP / chain | `app/jcl/CLOSEFIL.jcl:22`, `app/scheduler/CardDemo.ca7:18` |
| WAITSTEP | COBSWAIT (calls MVSWAIT) | - | 10 jobs | `app/jcl/WAITSTEP.jcl:1`, `app/scheduler/CardDemo.ca7:99` |
| READACCT / READCARD / READCUST / READXREF | CBACT01C / CBACT02C / CBCUS01C / CBACT03C | - | CA-7 chain from CLOSEFIL | `app/scheduler/CardDemo.ca7:342` |
| CBEXPORT / CBIMPORT | CBEXPORT / CBIMPORT | IDCAMS | not scheduled | `app/jcl/CBEXPORT.jcl:1`, `app/jcl/CBIMPORT.jcl:1` |
| File definition jobs (ACCTFILE, CARDFILE, CUSTFILE, XREFFILE, TRANFILE, TRANIDX, TRANTYPE, TRANCATG, TCATBALF, DISCGRP, DUSRSECJ, DEFGDGB, DEFGDGD, ...) | - | IDCAMS DEFINE/REPRO | setup, partly scheduled | `app/jcl/ACCTFILE.jcl:36` |
| IMS jobs (DBPAUTP0, LOADPADB, UNLDPADB, UNLDGSAM) | DFSURGU0 (IBM), PAUDBLOD, PAUDBUNL, DBUNLDGS | DFSRRC00 | not scheduled | `app/app-authorization-ims-db2-mq/jcl/LOADPADB.JCL:26` |

## Data stores and users
| Store | Type | Definition | Programs (read/write) | Jobs |
|---|---|---|---|---|
| ACCTDATA | VSAM KSDS key 11 rec 300 | `app/catlg/LISTCAT.txt:22` | CBACT01C, CBACT04C, CBEXPORT, CBTRN02C, COACCT01, COACTUPC, COACTVWC, COBIL00C, COPAUA0C, COPAUS0C | ACCTFILE, INTCALC, POSTTRAN, READACCT |
| CARDDATA (+AIX key 11 off 16) | VSAM KSDS key 16 rec 150 | `app/catlg/LISTCAT.txt:164` | CBACT02C, CBEXPORT, COCRDLIC, COCRDSLC, COCRDUPC | CARDFILE, READCARD |
| CARDXREF (+AIX key 11 off 25) | VSAM KSDS key 16 rec 50 | `app/catlg/LISTCAT.txt:365` | CBACT03C, CBACT04C, CBTRN02C, CBTRN03C, COPAUA0C, COTRN02C | XREFFILE, POSTTRAN |
| CUSTDATA | VSAM KSDS key 9 rec 500 | `app/catlg/LISTCAT.txt:595` | CBCUS01C, CBEXPORT, COACTUPC, COACTVWC, COPAUA0C, COPAUS0C | CUSTFILE, READCUST |
| TRANSACT (+AIX key 26 off 304) | VSAM KSDS key 16 rec 350 | `app/catlg/LISTCAT.txt:3555` | CBTRN02C, COBIL00C, COTRN00C-02C | POSTTRAN, TRANBKP, COMBTRAN |
| TCATBALF, DISCGRP, TRANTYPE, TRANCATG | VSAM KSDS | `app/catlg/LISTCAT.txt:1334` | CBACT04C, CBTRN02C, CBTRN03C | INTCALC, TRANREPT |
| USRSEC | VSAM KSDS key 8 rec 80 | `app/catlg/LISTCAT.txt:3846` | COSGN00C, COUSR00C-03C | DUSRSECJ |
| GDGs (DALYREJS, SYSTRAN, TRANREPT, TRANSACT.BKUP/DALY/COMBINED, TCATBALF.BKUP, ...) | GDG limit 5 | `app/jcl/DEFGDGB.jcl:24` | CBTRN02C, CBACT04C, CBTRN03C | POSTTRAN, INTCALC, TRANREPT |
| TRANSACTION_TYPE | Db2 table PK TR_TYPE | `app/app-transaction-type-db2/ddl/TRNTYPE.ddl:1` | COBTUPDT (I/U/D), COTRTLIC (select/update/delete), COTRTUPC (select/insert/update/delete) | CREADB2, MNTTRDB2, TRANEXTR |
| TRANSACTION_TYPE_CATEGORY | Db2 table, FK to TRANSACTION_TYPE | `app/app-transaction-type-db2/ddl/TRNTYCAT.ddl:1` | none in programs | CREADB2, TRANEXTR |
| AUTHFRDS | Db2 table PK CARD_NUM, AUTH_TS | `app/app-authorization-ims-db2-mq/ddl/AUTHFRDS.ddl:1` | COPAUS2C (insert/update) | - |
| DBPAUTP0 / DBPAUTX0 | IMS HIDAM + index | `app/app-authorization-ims-db2-mq/ims/DBPAUTP0.dbd:18` | CBPAUP0C, COPAUA0C, COPAUS0C, COPAUS1C, PAUDBLOD, PAUDBUNL | CBPAUP0J, LOADPADB, UNLDPADB |
| PASFLDBD / PADFLDBD | IMS GSAM | `app/app-authorization-ims-db2-mq/ims/PASFLDBD.DBD:22` | DBUNLDGS | UNLDGSAM |
| CARD.DEMO.REPLY.ACCT / REPLY.DATE / ERROR | MQ queues (no MQSC in export) | `app/app-vsam-mq/cbl/COACCT01.cbl:233` | COACCT01, CODATE01 | - |
| JOBS | CICS TD queue (extra-partition, internal reader) | `app/cbl/CORPT00C.cbl:507` | CORPT00C | - |
| CSSL | CICS-supplied TD queue (message log), not defined in the CSD export | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:1002` | COPAUA0C | - |
| INPFILE | sequential, 53-byte records | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:1` | COBTUPDT | MNTTRDB2 |

## Shared copybooks
| Copybook | Programs | Files / datasets it describes | Source |
|---|---|---|---|
| COCOM01Y | 21 online programs | CICS COMMAREA (navigation contract incl. CDEMO-TO-PROGRAM) | `app/cpy/COCOM01Y.cpy:1` |
| CVACT01Y | 14 | ACCTDATA record (300 bytes) | `app/cpy/CVACT01Y.cpy:1` |
| CVACT03Y | 14 | CARDXREF record | `app/cpy/CVACT03Y.cpy:1` |
| CVTRA05Y | 11 | TRANSACT record | `app/cpy/CVTRA05Y.cpy:1` |
| CVACT02Y | 10 | CARDDATA record | `app/cpy/CVACT02Y.cpy:1` |
| CVCUS01Y | 10 | CUSTDATA record | `app/cpy/CVCUS01Y.cpy:1` |
| CSUSR01Y | 14 | USRSEC record | `app/cpy/CSUSR01Y.cpy:1` |
| DCLTRTYP | 3 (COBTUPDT, COTRTLIC, COTRTUPC) | Db2 TRANSACTION_TYPE host variables | `app/app-transaction-type-db2/dcl/DCLTRTYP.dcl:28` |
| CMQ* | 3 MQ programs | IBM MQ structures (not in export) | `app/app-vsam-mq/cbl/COACCT01.cbl:233` |

## Build and runtime options
| Option set | Applies to | Behaviour impact | Source |
|---|---|---|---|
| None in the export | all programs | No CBL/PROCESS cards, compile JCL, BIND or CEEOPTS members exist, so TRUNC/ARITH/NUMPROC are unknown. Phase 6 assumes TRUNC(STD) semantics for binary fields; open question for the systems programmers. | `app/app-transaction-type-db2/jcl/CREADB21.jcl:40` |

## Programs by complexity
| Program | Runtime | LOC | Complexity | Why |
|---|---|---|---|---|
| COACTUPC | online | 3368 | High | 51 GO TO, 43 REDEFINES `app/cbl/COACTUPC.cbl:1` |
| COTRTLIC | online | 1597 | High | 28 GO TO, Db2 cursor paging, 12 REDEFINES `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:1` |
| COTRTUPC | online | 1241 | Medium | 23 GO TO, Db2 CRUD `app/app-transaction-type-db2/cbl/COTRTUPC.cbl:1` |
| CBSTM03A | batch | 784 | High | ALTER (4) and GO TO `app/cbl/CBSTM03A.CBL:300` |
| COPAUA0C | online | 771 | High | MQ + IMS + VSAM in one program `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:262` |
| COACCT01 | online | 500 | Medium | MQ-triggered, VSAM read `app/app-vsam-mq/cbl/COACCT01.cbl:233` |
| CODATE01 | online | 409 | Low | MQ-triggered, ASKTIME/FORMATTIME `app/app-vsam-mq/cbl/CODATE01.cbl:182` |
| COBTUPDT | batch | 177 | Low | Straight-line Db2 maintenance `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:137` |
| Remaining CICS programs (COSGN00C, COMEN01C, COUSR*, COTRN*, COCRD*, COBIL00C, CORPT00C, COPAUS*) | online | 172-1194 | Medium | Pseudo-conversational BMS screens with GO TO `app/cbl/COSGN00C.cbl:1` |
| Remaining batch (CBACT01C-04C, CBCUS01C, CBTRN01C-03C, CBEXPORT, CBIMPORT, PAUD*, DBUNLDGS, CBPAUP0C, CSUTLDTC, COBSWAIT, assembler) | batch | 13-619 | Low-Medium | Sequential/VSAM file processing `app/cbl/CBTRN02C.cbl:1` |

## Open questions
1. Which scheduler is live, CA-7 or Control-M? Both export the same nightly chain (`app/scheduler/CardDemo.ca7:18`, `app/scheduler/CardDemo.controlm:4`). Owner: operations.
2. Are CLOSEFIL1/CLOSEFIL2 real jobs (`app/scheduler/CardDemo.ca7:216`)? No JCL exists for them.
3. Is transaction CDV1 / program COCRDSEC live (`app/csd/CARDDEMO.CSD:388`)?
4. JES2 or JES3, DFSORT or SyncSort, and which security product (RACF/ACF2/TSS)? None is determinable from the export.
5. Compiler options (TRUNC, ARITH, NUMPROC): none in the export.
6. MQ queue definitions and trigger monitors for CDRA/CDRD/CP00 are not in the export (`app/app-vsam-mq/cbl/COACCT01.cbl:227`).

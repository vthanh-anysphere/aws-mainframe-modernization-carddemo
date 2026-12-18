# Inventory findings: CardDemo (round 5 evaluation run)

_Phase 1. Interprets `inventory.json` (facts) and adds judgment. Kit main `2beeadb`. No external knowledge sources were used (`knowledge-sources.json`: none, by the repo owner's evaluation rule)._

## Summary
- Programs: 46 (batch 21, online 25). Code LOC: COBOL 22904, PL/I 0, Assembler 75.
- Entry points: CICS transactions 25 (24 with source), batch jobs 46, scheduled jobs 30, MQ/TD triggers 3 MQ-triggered programs (COACCT01, CODATE01, COPAUA0C) and 1 TD queue (JOBS).
- Data stores: Db2 tables 3, VSAM clusters 15 (+3 AIX), GDG bases 10, IMS databases 4 DBDs (2 GSAM), MQ queues 3 named + run-time names, sequential datasets: see Data stores.

## Technology profile
| Category | Product | Kit support | Gap and plan | Evidence |
|---|---|---|---|---|
| Batch job control | z/OS JCL | deep | None; JES flavour not determinable (no JES statements): open question for operations. | `app/jcl/ACCTFILE.jcl:1` |
| Batch job control | TSO batch | partial | DSN RUN and BIND parsed; other TSO commands in SYSTSIN are read by hand when a job is in scope. MNTTRDB2 (POC) only runs DSN RUN PROGRAM(COBTUPDT), fully parsed. | `app/app-transaction-type-db2/jcl/CREADB21.jcl:40` |
| Job schedulers | Control-M | deep | None. | `app/scheduler/CardDemo.controlm:4` |
| Job schedulers | CA-7 | partial | LJOB listing parsed; CLOSEFIL1/CLOSEFIL2 blocks skipped (names > 8 chars) and 208 JOB INFORMATION lines not interpreted. Read by hand in phase 2; which scheduler runs production is an open question (two exports exist). | `app/scheduler/CardDemo.ca7:18` |
| Online transaction monitors | CICS | deep | None for the POC. Dynamic XCTL resolved in phase 2. | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:25` |
| Data stores | Db2 | deep | None. | `app/app-transaction-type-db2/ddl/TRNTYPE.ddl:1` |
| Data stores | IMS DB | partial | DL/I SSAs not decoded: authorization app (out of POC scope) needs hand reading or a specialist tool; decided by the architecture lead when that app is scoped. | `app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl:223` |
| Data stores | VSAM | deep | None. | `app/catlg/LISTCAT.txt:22` |
| Data stores | Sequential and GDG | deep | None. | `app/jcl/DEFGDGB.jcl:24` |
| Messaging and file transfer | IBM MQ | partial | Message layouts not mapped; COACCT01/CODATE01 (POC) layouts read by hand in phase 3 and 4. Queue manager and MQSC objects are not in the export: ask the MQ admin. | `app/app-vsam-mq/cbl/COACCT01.cbl:233` |
| Messaging and file transfer | FTP | detected | Transfer commands not parsed; FTPJCLS is out of POC scope. Read by hand if scoped; owner: operations. | `app/jcl/FTPJCL.JCL:30` |
| Languages and 4GLs | COBOL | deep | None. | `app/cbl/COSGN00C.cbl:1` |
| Languages and 4GLs | Assembler | partial | Logic not parsed: COBDATFT (date formatting) and MVSWAIT become small Java utilities if scoped; read by hand. | `app/asm/COBDATFT.asm:17` |
| Utilities | PGM=SORT | partial | DFSORT vs SyncSort not determinable: ask systems programmers. Not in POC. | `app/jcl/COMBTRAN.jcl:22` |
| Utilities | IDCAMS | deep | None. | `app/jcl/ACCTFILE.jcl:22` |
| Utilities | IEBGENER | deep | None. | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:31` |
| Utilities | IEFBR14 | deep | None. | `app/app-transaction-type-db2/jcl/CREADB21.jcl:64` |
| Utilities | SDSF | detected | Control statements (open/close CICS files) not parsed; OPENFIL/CLOSEFIL operations steps; replaced by platform operations, not migrated. | `app/jcl/CLOSEFIL.jcl:22` |
| Compiler and runtime | LE callable services | partial | CEE3ABD/CEEDAYS semantics reproduced by hand (abend -> exception; CEEDAYS -> CobolDates). Not used by POC programs. | `app/cbl/CBACT01C.cbl:410` |
| Security | none detected | n/a | Security product not determinable: ask security administration. | `app/csd/CARDDEMO.CSD:388` |

## Classified unknown members
| File | Class | Evidence |
|---|---|---|
| `app/data/ASCII/acctdata.txt` | Seed data: account master records (CVACT01Y layout, ASCII zoned with overpunch) | `app/data/ASCII/acctdata.txt:1` |
| `app/data/ASCII/carddata.txt` | Seed data: card records (CVACT02Y layout) | `app/data/ASCII/carddata.txt:1` |
| `app/data/ASCII/cardxref.txt` | Seed data: card cross-reference (CVACT03Y layout) | `app/data/ASCII/cardxref.txt:1` |
| `app/data/ASCII/custdata.txt` | Seed data: customer records (CVCUS01Y layout) | `app/data/ASCII/custdata.txt:1` |
| `app/data/ASCII/dailytran.txt` | Seed data: daily transactions input to POSTTRAN (CVTRA06Y layout) | `app/data/ASCII/dailytran.txt:1` |
| `app/data/ASCII/discgrp.txt` | Seed data: disclosure groups (CVTRA02Y layout) | `app/data/ASCII/discgrp.txt:1` |
| `app/data/ASCII/tcatbal.txt` | Seed data: transaction category balances (CVTRA01Y layout) | `app/data/ASCII/tcatbal.txt:1` |
| `app/data/ASCII/trancatg.txt` | Seed data: transaction categories (CVTRA04Y layout); feeds TRANSACTION_TYPE_CATEGORY | `app/data/ASCII/trancatg.txt:1` |
| `app/data/ASCII/trantype.txt` | Seed data: transaction types (CVTRA03Y layout); feeds TRANSACTION_TYPE (POC) | `app/data/ASCII/trantype.txt:1` |
| `app/data/EBCDIC/AWS.M2.CARDDEMO.DALYTRAN.PS.INIT` | Seed data: one binary-zero initialisation record for the daily transaction file | `app/data/EBCDIC/AWS.M2.CARDDEMO.DALYTRAN.PS.INIT:1` |

## Parse gaps
| File | What it is | Matters? | Evidence |
|---|---|---|---|
| `app/scheduler/CardDemo.ca7` | CA-7 LJOB listing; jobs CLOSEFIL1 and CLOSEFIL2 have 9-character names, invalid in CA-7, so their blocks and triggers are skipped | Yes for wave order: TRANCATG and TCATBALF show no predecessor because their trigger came from CLOSEFIL1/2. Read by hand in phase 2; ask the owner whether the export was edited | `app/scheduler/CardDemo.ca7:216` |
| `app/scheduler/CardDemo.ca7` | 208 JOB INFORMATION header lines of the listing (job attributes, not dependencies) | No: no dependency data in them | `app/scheduler/CardDemo.ca7:18` |

## Unresolved references
| Reference | Type (missing / vendor / generated / dynamic) | Referenced from | Action / owner |
|---|---|---|---|
| CDEMO-ADMIN-OPT-PGMNAME | dynamic | COADM01C XCTL `app/cbl/COADM01C.cbl:146` (table `app/cpy/COADM02Y.cpy:29`) | Resolve in phase 2 from the FILLER VALUE table; not in POC | 
| CDEMO-MENU-OPT-PGMNAME | dynamic | COMEN01C XCTL `app/cbl/COMEN01C.cbl:185` (table `app/cpy/COMEN02Y.cpy:28`) | Resolve in phase 2; not in POC |
| CDEMO-TO-PROGRAM | dynamic | XCTL sites in 20 programs incl. COTRTLIC `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:620` | Inventory lists candidates (COADM01C, COTRTUPC); resolve in phase 2 |
| CCARD-NEXT-PROG | dynamic | card programs `app/cbl/COCRDLIC.cbl:1` | Resolve in phase 2 |
| DFHAID, DFHBMSCA | vendor (CICS) | 21 online programs, e.g. `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:1` | IBM CICS library; not migrated (facade maps AID keys) |
| CMQV, CMQGMOV, CMQMDV, CMQODV, CMQPMOV, CMQTML | vendor (MQ) | COACCT01, CODATE01, COPAUA0C, e.g. `app/app-vsam-mq/cbl/COACCT01.cbl:233` | IBM MQ library; not in export, so reason/completion codes must not be invented (owner: MQ admin) |
| CEE3ABD, CEEDAYS, CBLTDLI, MQOPEN/MQGET/MQPUT/MQPUT1/MQCLOSE | vendor (LE, IMS, MQ) | `app/cbl/CBACT01C.cbl:410` | Runtime services; reproduced by adapters |

## Programs referenced but missing
| Program | Referenced by | Likely cause | Action / owner |
|---|---|---|---|
| COCRDSEC | CICS transaction CDV1 `app/csd/CARDDEMO.CSD:388`; DEFINE PROGRAM `app/csd/CARDDEMO.CSD:211` | Defined in the CSD but no source was shipped (developer/test transaction) | Ask the application owner whether CDV1 is live; out of POC scope |

## Programs with no inbound reference
| Program | Evidence searched | Verdict |
|---|---|---|
| CBTRN01C | No JCL step, CSD entry, CALL/XCTL, scheduler job or trigger names it (grep of `app/jcl`, `app/csd`, `app/scheduler`); it reads the same daily file as CBTRN02C `app/cbl/CBTRN01C.cbl:1` | Probably superseded by CBTRN02C (POSTTRAN); not dead until the owner confirms. Out of POC scope |

## Online entry points
| Transid | Program | Mapsets | Files / queues | Source |
|---|---|---|---|---|
| CPVD | COPAUS1C | COPAU01 |  | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:39` |
| CPVS | COPAUS0C | COPAU00 | ACCTDAT, CUSTDAT, CXACAIX | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:49` |
| CP00 | COPAUA0C |  | ACCTDAT, CCXREF, CUSTDAT | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:59` |
| CTLI | COTRTLIC | COTRTLI |  | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:25` |
| CTTU | COTRTUPC | COTRTUP |  | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:35` |
| CDRA | COACCT01 |  | ACCTDAT | `app/app-vsam-mq/csd/CRDDEMOM.csd:17` |
| CDRD | CODATE01 |  |  | `app/app-vsam-mq/csd/CRDDEMOM.csd:27` |
| CAUP | COACTUPC | COACTUP | ACCTDAT, CUSTDAT, CXACAIX | `app/csd/CARDDEMO.CSD:306` |
| CAVW | COACTVWC | COACTVW | ACCTDAT, CUSTDAT, CXACAIX | `app/csd/CARDDEMO.CSD:317` |
| CA00 | COADM01C | COADM01 |  | `app/csd/CARDDEMO.CSD:327` |
| CB00 | COBIL00C | COBIL00 | ACCTDAT, CXACAIX, TRANSACT | `app/csd/CARDDEMO.CSD:337` |
| CCDL | COCRDSLC | COCRDSL | CARDAIX, CARDDAT | `app/csd/CARDDEMO.CSD:347` |
| CCLI | COCRDLIC | COCRDLI | CARDDAT | `app/csd/CARDDEMO.CSD:357` |
| CCUP | COCRDUPC | COCRDUP | CARDDAT | `app/csd/CARDDEMO.CSD:367` |
| CC00 | COSGN00C | COSGN00 | USRSEC | `app/csd/CARDDEMO.CSD:378` |
| CDV1 | COCRDSEC (not in export) |  |  | `app/csd/CARDDEMO.CSD:388` |
| CM00 | COMEN01C | COMEN01 |  | `app/csd/CARDDEMO.CSD:399` |
| CR00 | CORPT00C | CORPT00 |  | `app/csd/CARDDEMO.CSD:409` |
| CT00 | COTRN00C | COTRN00 | TRANSACT | `app/csd/CARDDEMO.CSD:419` |
| CT01 | COTRN01C | COTRN01 | TRANSACT | `app/csd/CARDDEMO.CSD:429` |
| CT02 | COTRN02C | COTRN02 | CCXREF, CXACAIX, TRANSACT | `app/csd/CARDDEMO.CSD:439` |
| CU00 | COUSR00C | COUSR00 | USRSEC | `app/csd/CARDDEMO.CSD:449` |
| CU01 | COUSR01C | COUSR01 | USRSEC | `app/csd/CARDDEMO.CSD:459` |
| CU02 | COUSR02C | COUSR02 | USRSEC | `app/csd/CARDDEMO.CSD:469` |
| CU03 | COUSR03C | COUSR03 | USRSEC | `app/csd/CARDDEMO.CSD:479` |

MQ-triggered: COACCT01 (CDRA) and CODATE01 (CDRD) get their input queue from the trigger message (`app/app-vsam-mq/cbl/COACCT01.cbl:197`, `app/app-vsam-mq/cbl/CODATE01.cbl:146`). TD queue JOBS is written by CORPT00C to submit TRANREPT (`app/cbl/CORPT00C.cbl:1`).

## Batch jobs and schedule
| Job | Programs | Utilities / control cards | Runs after | Source |
|---|---|---|---|---|
| CBPAUP0J | CBPAUP0C | ims | CLOSEFIL | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:1` |
| DBPAUTP0 | DFSURGU0 | allocate, ims |  | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:1` |
| LOADPADB | PAUDBLOD | ims |  | `app/app-authorization-ims-db2-mq/jcl/LOADPADB.JCL:1` |
| UNLDGSAM | DBUNLDGS | ims |  | `app/app-authorization-ims-db2-mq/jcl/UNLDGSAM.JCL:1` |
| UNLDPADB | PAUDBUNL | allocate, ims |  | `app/app-authorization-ims-db2-mq/jcl/UNLDPADB.JCL:1` |
| CREADB2 | DSNTEP4, DSNTIAD | allocate, tso |  | `app/app-transaction-type-db2/jcl/CREADB21.jcl:1` |
| MNTTRDB2 | COBTUPDT | tso |  | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:1` |
| TRANEXTR | DSNTIAUL | allocate, copy, tso | MNTTRDB2 | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:1` |
| ACCTFILE |  | vsam |  | `app/jcl/ACCTFILE.jcl:1` |
| CARDFILE |  | sdsf, vsam |  | `app/jcl/CARDFILE.jcl:1` |
| CBADMCDJ |  | cics-csd |  | `app/jcl/CBADMCDJ.jcl:1` |
| CBEXPORT | CBEXPORT | vsam |  | `app/jcl/CBEXPORT.jcl:1` |
| CBIMPORT | CBIMPORT |  |  | `app/jcl/CBIMPORT.jcl:1` |
| CLOSEFIL |  | sdsf | MNTTRDB2, OPENFIL, WAITSTEP | `app/jcl/CLOSEFIL.jcl:1` |
| COMBTRAN |  | sort, vsam | INTCALC | `app/jcl/COMBTRAN.jcl:1` |
| CREASTMT | CBSTM03A | allocate, sort, vsam | CLOSEFIL | `app/jcl/CREASTMT.JCL:1` |
| CUSTFILE |  | sdsf, vsam |  | `app/jcl/CUSTFILE.jcl:1` |
| DALYREJS |  | vsam |  | `app/jcl/DALYREJS.jcl:1` |
| DEFCUST |  | vsam |  | `app/jcl/DEFCUST.jcl:1` |
| DEFGDGB |  | vsam |  | `app/jcl/DEFGDGB.jcl:1` |
| DEFGDGD |  | copy, vsam |  | `app/jcl/DEFGDGD.jcl:1` |
| DISCGRP |  | vsam | CLOSEFIL | `app/jcl/DISCGRP.jcl:1` |
| DUSRSECJ |  | allocate, copy, vsam |  | `app/jcl/DUSRSECJ.jcl:1` |
| ESDSRRDS |  | allocate, copy, vsam |  | `app/jcl/ESDSRRDS.jcl:1` |
| FTPJCLS |  | transfer |  | `app/jcl/FTPJCL.JCL:1` |
| INTCALC | CBACT04C |  | CLOSEFIL | `app/jcl/INTCALC.jcl:1` |
| INTRDRJ1 |  | copy, vsam |  | `app/jcl/INTRDRJ1.JCL:1` |
| INTRDRJ2 |  | vsam |  | `app/jcl/INTRDRJ2.JCL:1` |
| OPENFIL |  | sdsf | WAITSTEP | `app/jcl/OPENFIL.jcl:1` |
| POSTTRAN | CBTRN02C |  | CBPAUP0J | `app/jcl/POSTTRAN.jcl:1` |
| PRTCATBL |  | allocate, sort | CLOSEFIL | `app/jcl/PRTCATBL.jcl:1` |
| READACCT | CBACT01C | allocate | CLOSEFIL | `app/jcl/READACCT.jcl:1` |
| READCARD | CBACT02C |  | READACCT | `app/jcl/READCARD.jcl:1` |
| READCUST | CBCUS01C |  | READCARD | `app/jcl/READCUST.jcl:1` |
| READXREF | CBACT03C |  | READCUST | `app/jcl/READXREF.jcl:1` |
| REPTFILE |  | vsam |  | `app/jcl/REPTFILE.jcl:1` |
| TCATBALF |  | vsam |  | `app/jcl/TCATBALF.jcl:1` |
| TRANBKP |  | vsam | CLOSEFIL | `app/jcl/TRANBKP.jcl:1` |
| TRANCATG |  | vsam |  | `app/jcl/TRANCATG.jcl:1` |
| TRANFILE |  | sdsf, vsam |  | `app/jcl/TRANFILE.jcl:1` |
| TRANIDX |  | vsam |  | `app/jcl/TRANIDX.jcl:1` |
| TRANREPT | CBTRN03C | sort |  | `app/jcl/TRANREPT.jcl:1` |
| TRANTYPE |  | vsam | CLOSEFIL | `app/jcl/TRANTYPE.jcl:1` |
| TXT2PDF1 |  | tso | CREASTMT | `app/jcl/TXT2PDF1.JCL:1` |
| WAITSTEP | COBSWAIT |  | COMBTRAN, DISCGRP, POSTTRAN, PRTCATBL, READXREF, TCATBALF, TRANBKP, TRANCATG, TRANTYPE, TXT2PDF1 | `app/jcl/WAITSTEP.jcl:1` |
| XREFFILE |  | vsam |  | `app/jcl/XREFFILE.jcl:1` |

Note: the CA-7 and Control-M rows for CLOSEFIL are merged by job name in `INVENTORY.md`; the MNTTRDB2 predecessor comes only from the Control-M WEEKLY folder (`app/scheduler/CardDemo.controlm:27`, folder WEEKLY-TransactionTypesDBRefresh), not CA-7.

## Data stores and users
| Store | Type | Definition | Programs (read/write) | Jobs |
|---|---|---|---|---|
| TRANSACTION_TYPE | Db2 table (TR_TYPE CHAR(2) PK, TR_DESCRIPTION VARCHAR(50)) | `app/app-transaction-type-db2/ddl/TRNTYPE.ddl:1` | COBTUPDT (I/U/D), COTRTLIC (R/U/D), COTRTUPC (R/I/U/D) | MNTTRDB2, CREADB2, TRANEXTR |
| TRANSACTION_TYPE_CATEGORY | Db2 table (FK to TRANSACTION_TYPE) | `app/app-transaction-type-db2/ddl/TRNTYCAT.ddl:1` | none in COBOL; DSNTIAUL unload | CREADB2, TRANEXTR |
| AUTHFRDS | Db2 table | `app/app-authorization-ims-db2-mq/ddl/AUTHFRDS.ddl:1` | COPAUS2C (I/U) | - |
| AWS.M2.CARDDEMO.ACCTDATA.ARRYPS | sequential/PS | `app/jcl/READACCT.jcl:25` | CBACT01C | READACCT |
| AWS.M2.CARDDEMO.ACCTDATA.IMPORT | sequential/PS | `app/jcl/CBIMPORT.jcl:38` | CBIMPORT | CBIMPORT |
| AWS.M2.CARDDEMO.ACCTDATA.PSCOMP | sequential/PS | `app/jcl/READACCT.jcl:23` | CBACT01C | READACCT |
| AWS.M2.CARDDEMO.ACCTDATA.VBPS | sequential/PS | `app/jcl/READACCT.jcl:27` | CBACT01C | READACCT |
| AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS | VSAM KSDS | `app/jcl/ACCTFILE.jcl:58` | CBACT01C, CBACT04C, CBEXPORT, CBTRN02C, COACCT01, COACTUPC, COACTVWC, COBIL00C, COPAUA0C, COPAUS0C | ACCTFILE, CBEXPORT, CREASTMT, INTCALC, POSTTRAN, READACCT |
| AWS.M2.CARDDEMO.CARDDATA.VSAM.AIX.PATH | VSAM PATH | `app/catlg/LISTCAT.txt:150` | COCRDSLC |  |
| AWS.M2.CARDDEMO.CARDDATA.VSAM.KSDS | VSAM KSDS | `app/jcl/CARDFILE.jcl:72` | CBACT02C, CBEXPORT, COCRDLIC, COCRDSLC, COCRDUPC | CARDFILE, CBEXPORT, READCARD |
| AWS.M2.CARDDEMO.CARDXREF.IMPORT | sequential/PS | `app/jcl/CBIMPORT.jcl:43` | CBIMPORT | CBIMPORT |
| AWS.M2.CARDDEMO.CARDXREF.VSAM.AIX.PATH | VSAM PATH | `app/jcl/INTCALC.jcl:31` | COACTUPC, COACTVWC, COBIL00C, COPAUS0C, COTRN02C | INTCALC |
| AWS.M2.CARDDEMO.CARDXREF.VSAM.KSDS | VSAM KSDS | `app/jcl/CBEXPORT.jcl:53` | CBACT03C, CBACT04C, CBEXPORT, CBTRN02C, CBTRN03C, COPAUA0C, COTRN02C | CBEXPORT, CREASTMT, INTCALC, POSTTRAN, READXREF, TRANREPT, XREFFILE |
| AWS.M2.CARDDEMO.CUSTDATA.IMPORT | sequential/PS | `app/jcl/CBIMPORT.jcl:33` | CBIMPORT | CBIMPORT |
| AWS.M2.CARDDEMO.CUSTDATA.VSAM.KSDS | VSAM KSDS | `app/jcl/CBEXPORT.jcl:49` | CBCUS01C, CBEXPORT, COACTUPC, COACTVWC, COPAUA0C, COPAUS0C | CBEXPORT, CREASTMT, CUSTFILE, READCUST |
| AWS.M2.CARDDEMO.DALYREJS | GDG base | `app/jcl/POSTTRAN.jcl:34` | CBTRN02C | POSTTRAN |
| AWS.M2.CARDDEMO.DALYTRAN.PS | sequential/PS | `app/jcl/POSTTRAN.jcl:30` | CBTRN02C | POSTTRAN |
| AWS.M2.CARDDEMO.DATEPARM | sequential/PS | `app/jcl/TRANREPT.jcl:73` | CBTRN03C | TRANREPT |
| AWS.M2.CARDDEMO.DISCGRP.VSAM.KSDS | VSAM KSDS | `app/jcl/DISCGRP.jcl:58` | CBACT04C | DISCGRP, INTCALC |
| AWS.M2.CARDDEMO.EXPORT.DATA | VSAM KSDS | `app/jcl/CBEXPORT.jcl:62` | CBEXPORT, CBIMPORT | CBEXPORT, CBIMPORT |
| AWS.M2.CARDDEMO.IMPORT.ERRORS | sequential/PS | `app/jcl/CBIMPORT.jcl:56` | CBIMPORT | CBIMPORT |
| AWS.M2.CARDDEMO.PAUTDB.CHILD.FILEO | sequential/PS | `app/app-authorization-ims-db2-mq/jcl/LOADPADB.JCL:38` | PAUDBLOD, PAUDBUNL | LOADPADB, UNLDPADB |
| AWS.M2.CARDDEMO.PAUTDB.ROOT.FILEO | sequential/PS | `app/app-authorization-ims-db2-mq/jcl/LOADPADB.JCL:36` | PAUDBLOD, PAUDBUNL | LOADPADB, UNLDPADB |
| AWS.M2.CARDDEMO.STATEMNT.HTML | sequential/PS | `app/jcl/CREASTMT.JCL:67` | CBSTM03A | CREASTMT |
| AWS.M2.CARDDEMO.STATEMNT.PS | sequential/PS | `app/jcl/CREASTMT.JCL:72` | CBSTM03A | CREASTMT, TXT2PDF1 |
| AWS.M2.CARDDEMO.SYSTRAN | GDG base | `app/jcl/COMBTRAN.jcl:25` | CBACT04C | COMBTRAN, INTCALC |
| AWS.M2.CARDDEMO.TCATBALF.VSAM.KSDS | VSAM KSDS | `app/jcl/INTCALC.jcl:27` | CBACT04C, CBTRN02C | INTCALC, POSTTRAN, PRTCATBL, TCATBALF |
| AWS.M2.CARDDEMO.TRANCATG.VSAM.KSDS | VSAM KSDS | `app/jcl/TRANCATG.jcl:58` | CBTRN03C | TRANCATG, TRANREPT |
| AWS.M2.CARDDEMO.TRANREPT | GDG base | `app/jcl/TRANREPT.jcl:76` | CBTRN03C | TRANREPT |
| AWS.M2.CARDDEMO.TRANSACT.DALY | GDG base | `app/jcl/TRANREPT.jcl:51` | CBTRN03C | TRANREPT |
| AWS.M2.CARDDEMO.TRANSACT.IMPORT | sequential/PS | `app/jcl/CBIMPORT.jcl:48` | CBIMPORT | CBIMPORT |
| AWS.M2.CARDDEMO.TRANSACT.VSAM.KSDS | VSAM KSDS | `app/jcl/CBEXPORT.jcl:55` | CBEXPORT, CBTRN02C, COBIL00C, COTRN00C, COTRN01C, COTRN02C | CBEXPORT, COMBTRAN, CREASTMT, POSTTRAN, TRANBKP, TRANFILE, TRANREPT |
| AWS.M2.CARDDEMO.TRANTYPE.VSAM.KSDS | VSAM KSDS | `app/jcl/TRANREPT.jcl:69` | CBTRN03C | TRANREPT, TRANTYPE |
| AWS.M2.CARDDEMO.USRSEC.VSAM.KSDS | VSAM KSDS | `app/jcl/DUSRSECJ.jcl:83` | COSGN00C, COUSR00C, COUSR01C, COUSR02C, COUSR03C | DUSRSECJ |
| INPFILE | sequential/PS | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:27` | COBTUPDT | MNTTRDB2 |
| CARD.DEMO.REPLY.ACCT, CARD.DEMO.REPLY.DATE, CARD.DEMO.ERROR | MQ queues (not defined in export) | `app/app-vsam-mq/cbl/COACCT01.cbl:198` | COACCT01, CODATE01 (put; names hard-coded, `app/app-vsam-mq/cbl/CODATE01.cbl:147`) | - |
| INPFILE | Sequential input, 53-byte records | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:27` | COBTUPDT (read) | MNTTRDB2 |

## Shared copybooks
| Copybook | Programs | Files / datasets it describes | Source |
|---|---|---|---|
| COCOM01Y | 21 online programs incl. COTRTLIC, COTRTUPC | CICS COMMAREA (CARDDEMO-COMMAREA) | `app/cpy/COCOM01Y.cpy:1` |
| CVACT01Y | 14 programs incl. COACCT01 | ACCTDATA VSAM KSDS record (300 bytes) | `app/cpy/CVACT01Y.cpy:1` |
| CVACT03Y | 14 programs | CARDXREF VSAM KSDS record | `app/cpy/CVACT03Y.cpy:1` |
| CVTRA05Y | 11 programs | TRANSACT VSAM KSDS record | `app/cpy/CVTRA05Y.cpy:1` |
| CVACT02Y | 10 programs | CARDDATA VSAM KSDS record | `app/cpy/CVACT02Y.cpy:1` |
| CVCUS01Y | 10 programs | CUSTDATA VSAM KSDS record | `app/cpy/CVCUS01Y.cpy:1` |
| CSUSR01Y | 14 programs | USRSEC record | `app/cpy/CSUSR01Y.cpy:1` |
| DCLTRTYP | COBTUPDT, COTRTLIC, COTRTUPC | TRANSACTION_TYPE host variables (DCLGEN) | `app/app-transaction-type-db2/dcl/DCLTRTYP.dcl:28` |
| CSDB2RPY / CSDB2RWY | COTRTLIC, COTRTUPC | Db2 error-message formatting work areas | `app/app-transaction-type-db2/cpy/CSDB2RPY.cpy:1` |
| COTTL01Y, CSDAT01Y, CSMSG01Y, CSMSG02Y, CSSTRPFY, CSSETATY, CSUTLDWY | online programs | screen titles, dates, messages, PF-key mapping, attribute setting, date utility | `app/cpy/CSSTRPFY.cpy:1` |

## Build and runtime options
| Option set | Applies to | Behaviour impact | Source |
|---|---|---|---|
| None in the export (0 CBL/PROCESS, compile, link or CEEOPTS members) | all programs | TRUNC, ARITH, NUMPROC unknown: assume TRUNC(STD), NUMPROC(NOPFD) and confirm with the owner before parity on binary fields | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:1` |
| Db2 plan CARDDEMO (BIND in CREADB2) | COBTUPDT, COTRTLIC, COTRTUPC | Isolation/currency not stated in export | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:30` |

## Programs by complexity
| Program | Runtime | LOC | Complexity | Why |
|---|---|---|---|---|
| COACTUPC | online | 3368 | High | comp3=4, redefines=43, goto=51, commarea_odo=1 `app/cbl/COACTUPC.cbl:22` |
| COTRTLIC | online | 1597 | High | comp3=8, redefines=12, goto=28, commarea_odo=1 `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:25` |
| COTRTUPC | online | 1241 | High | comp3=1, redefines=2, goto=23, commarea_odo=1 `app/app-transaction-type-db2/cbl/COTRTUPC.cbl:22` |
| COCRDUPC | online | 1194 | High | redefines=8, goto=21, commarea_odo=1 `app/cbl/COCRDUPC.cbl:23` |
| COCRDLIC | online | 1093 | Medium | comp3=1, redefines=6, goto=16, commarea_odo=1 `app/cbl/COCRDLIC.cbl:26` |
| COPAUS0C | online | 792 | High | redefines=2, commarea_odo=1, IMS `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:23` |
| CBSTM03A | batch | 784 | High | comp3=1, redefines=1, alter=4, goto=14 `app/cbl/CBSTM03A.CBL:2` |
| COPAUA0C | online | 771 | High | comp3=3, redefines=2, IMS, MQ `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:23` |
| COACTVWC | online | 703 | Medium | redefines=2, goto=9, commarea_odo=1 `app/cbl/COACTVWC.cbl:22` |
| COCRDSLC | online | 642 | Medium | redefines=6, goto=9, commarea_odo=1 `app/cbl/COCRDSLC.cbl:23` |
| CBTRN02C | batch | 619 | Medium | redefines=2 `app/cbl/CBTRN02C.cbl:23` |
| COTRN02C | online | 614 | Medium | commarea_odo=1 `app/cbl/COTRN02C.cbl:23` |
| CBACT04C | batch | 552 | Medium | redefines=2 `app/cbl/CBACT04C.cbl:23` |
| CBTRN03C | batch | 545 | Medium | comp3=2, redefines=1 `app/cbl/CBTRN03C.cbl:23` |
| COUSR00C | online | 531 | Medium | commarea_odo=1 `app/cbl/COUSR00C.cbl:23` |
| COTRN00C | online | 529 | Medium | commarea_odo=1 `app/cbl/COTRN00C.cbl:23` |
| COACCT01 | online | 500 | Medium | comp3=1, redefines=2, MQ `app/app-vsam-mq/cbl/COACCT01.cbl:2` |
| CORPT00C | online | 498 | Medium | redefines=1, goto=1, commarea_odo=1 `app/cbl/CORPT00C.cbl:24` |
| COPAUS1C | online | 461 | High | redefines=1, commarea_odo=1, IMS `app/app-authorization-ims-db2-mq/cbl/COPAUS1C.cbl:23` |
| COBIL00C | online | 420 | Low | comp3=1, commarea_odo=1 `app/cbl/COBIL00C.cbl:24` |
| CBTRN01C | batch | 415 | Medium | redefines=1 `app/cbl/CBTRN01C.cbl:23` |
| CODATE01 | online | 409 | Low | comp3=1, MQ `app/app-vsam-mq/cbl/CODATE01.cbl:2` |
| CBEXPORT | batch | 396 | Low | straight-line `app/cbl/CBEXPORT.cbl:2` |
| CBACT01C | batch | 358 | Medium | comp3=2, redefines=2 `app/cbl/CBACT01C.cbl:23` |
| CBIMPORT | batch | 337 | Low | straight-line `app/cbl/CBIMPORT.cbl:2` |
| COUSR02C | online | 303 | Low | commarea_odo=1 `app/cbl/COUSR02C.cbl:23` |
| CBPAUP0C | batch | 266 | High | straight-line, IMS `app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl:23` |
| PAUDBLOD | batch | 251 | High | comp3=2, IMS `app/app-authorization-ims-db2-mq/cbl/PAUDBLOD.CBL:18` |
| COUSR03C | online | 251 | Low | commarea_odo=1 `app/cbl/COUSR03C.cbl:23` |
| COTRN01C | online | 231 | Low | commarea_odo=1 `app/cbl/COTRN01C.cbl:23` |
| COMEN01C | online | 213 | Low | commarea_odo=1 `app/cbl/COMEN01C.cbl:23` |
| PAUDBUNL | batch | 207 | High | comp3=1, IMS `app/app-authorization-ims-db2-mq/cbl/PAUDBUNL.CBL:18` |
| COPAUS2C | online | 201 | Medium | redefines=1, comp3=1 `app/app-authorization-ims-db2-mq/cbl/COPAUS2C.cbl:23` |
| DBUNLDGS | batch | 198 | High | comp3=1, IMS `app/app-authorization-ims-db2-mq/cbl/DBUNLDGS.CBL:18` |
| COUSR01C | online | 198 | Low | commarea_odo=1 `app/cbl/COUSR01C.cbl:23` |
| COADM01C | online | 189 | Low | commarea_odo=1 `app/cbl/COADM01C.cbl:23` |
| COBTUPDT | batch | 177 | Low | straight-line `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:23` |
| COSGN00C | online | 172 | Low | commarea_odo=1 `app/cbl/COSGN00C.cbl:23` |
| CBSTM03B | batch | 162 | Low | goto=13 `app/cbl/CBSTM03B.CBL:2` |
| CBACT03C | batch | 130 | Medium | redefines=1 `app/cbl/CBACT03C.cbl:23` |
| CBCUS01C | batch | 130 | Medium | redefines=1 `app/cbl/CBCUS01C.cbl:23` |
| CBACT02C | batch | 129 | Medium | redefines=1 `app/cbl/CBACT02C.cbl:23` |
| CSUTLDTC | batch | 114 | High | redefines=3, occurs_depending=2 `app/cbl/CSUTLDTC.cbl:20` |
| COBDATFT | batch | 61 | Low | straight-line `app/asm/COBDATFT.asm:17` |
| MVSWAIT | batch | 14 | Low | straight-line `app/asm/MVSWAIT.asm:17` |
| COBSWAIT | batch | 13 | Low | straight-line `app/cbl/COBSWAIT.cbl:23` |

## Open questions
1. Which scheduler runs production, CA-7 or Control-M? Both exports exist and disagree (CA-7 has no MNTTRDB2). `app/scheduler/CardDemo.ca7:18`
2. CLOSEFIL1/CLOSEFIL2: were these names edited in the CA-7 export? `app/scheduler/CardDemo.ca7:216`
3. Is transaction CDV1 / COCRDSEC live? `app/csd/CARDDEMO.CSD:388`
4. Is CBTRN01C retired? `app/cbl/CBTRN01C.cbl:1`
5. Compiler options (TRUNC, NUMPROC, ARITH) and the EBCDIC code page are not in the export. `app/data/ASCII/acctdata.txt:1`
6. JES flavour, SORT product and security product (see Technology profile). `app/jcl/COMBTRAN.jcl:22`

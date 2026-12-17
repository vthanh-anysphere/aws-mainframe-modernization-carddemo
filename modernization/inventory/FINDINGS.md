# Inventory findings: CardDemo

_Phase 1. Interprets `inventory.json` (facts from `tools/inventory.py`, kit `f2208fe`) and adds judgment. Every table row cites at least one physical `file:line`. External knowledge sources: none (recorded in `knowledge-sources.json`: "POC run: no external sources by request"), so there are no claims and no contradictions._

## Summary
- Programs: 46 (batch 21, online 25). Code LOC: COBOL 22904, PL/I 0, Assembler 75.
- Entry points: CICS transactions 25 (24 with source; CDV1's program is missing), batch jobs 48, scheduled jobs 30, MQ/TD triggers 3 MQ-triggered programs (COPAUA0C, COACCT01, CODATE01; trigger monitor not in export) and 0 TD triggers.
- Data stores: Db2 tables 3, VSAM clusters 15 (plus 3 AIX with paths), GDG bases 10, IMS databases 4 DBDs (1 HIDAM, 1 index, 2 GSAM), MQ queues 3 literal names plus run-time names, sequential datasets: the remaining entries of `xref.datasets` (92 datasets cross-referenced in total).

## Technology profile
_Products from the "Technology profile" section of `INVENTORY.md`, each confirmed by opening its first evidence line. The rows below kit "deep" support are the technology gaps; each says what it means for the migration and who decides._

| Category | Product | Kit support | Gap and plan | Evidence |
|---|---|---|---|---|
| batch | z/OS JCL | deep | No gap: parsed deeply. | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:1` |
| batch | TSO batch | partial | Gap. IKJEFT01 runs Db2 utilities (DSNTEP4/DSNTIAD/DSNTIAUL) and BIND/FREE; only DSN RUN and BIND are parsed. Read the remaining SYSTSIN by hand in phase 4/6 for the Db2 jobs. Decides: data owner. | `app/app-transaction-type-db2/jcl/CREADB21.jcl:40` |
| scheduler | Control-M | deep | No gap: parsed deeply. | `app/scheduler/CardDemo.controlm:1` |
| scheduler | CA-7 | partial | Gap. LJOB triggers are parsed (CLOSEFIL triggers CBPAUP0J, TRANTYPE, READACCT, CREASTMT, PRTCATBL); SCHID calendars are recorded but not resolved, and two invalid job names are skipped (see Parse gaps). Read schedules by hand for cutover. Decides: operations/scheduling team. | `app/scheduler/CardDemo.ca7:1` |
| online | CICS | deep | No gap: parsed deeply. | `app/app-authorization-ims-db2-mq/bms/COPAU00.bms:19` |
| data | Db2 | deep | No gap: parsed deeply. | `app/app-authorization-ims-db2-mq/cbl/COPAUS2C.cbl:141` |
| data | IMS DB | partial | Gap. DBD/PSB parsed; DL/I SSAs not decoded. Authorization module only. Read DL/I calls by hand in phase 3; needs an IMS-to-PostgreSQL parent/child design in phase 4. Decides: architecture lead (scoping) and data owner. | `app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl:223` |
| data | VSAM | deep | No gap: parsed deeply. | `app/catlg/LISTCAT.txt:22` |
| data | Sequential and GDG | deep | No gap: parsed deeply. | `app/app-authorization-ims-db2-mq/cbl/PAUDBLOD.CBL:26` |
| transfer | IBM MQ | partial | Gap (partial). Read by hand in later phases. | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:262` |
| transfer | FTP | detected | Gap. One FTP step (FTPJCL); commands not parsed. Out of scope for the POC; read by hand when its job is migrated. Decides: operations. | `app/jcl/FTPJCL.JCL:30` |
| language | COBOL | deep | No gap: parsed deeply. | `app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl:23` |
| language | Assembler | partial | Gap. COBDATFT (date formatting) and MVSWAIT (wait) logic not parsed. Small utilities: re-implement by hand as a Java library when a scope needs them. Decides: architecture lead. | `app/asm/COBDATFT.asm:17` |
| utility | PGM=SORT | partial | Gap (partial). Read by hand in later phases. | `app/jcl/COMBTRAN.jcl:22` |
| utility | IDCAMS | deep | No gap: parsed deeply. | `app/jcl/ACCTFILE.jcl:22` |
| utility | IEBGENER | deep | No gap: parsed deeply. | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:31` |
| utility | IEFBR14 | deep | No gap: parsed deeply. | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:7` |
| utility | SDSF | detected | Gap (detected). Read by hand in later phases. | `app/jcl/CARDFILE.jcl:22` |
| build | LE callable services | partial | Gap (partial). Read by hand in later phases. | `app/cbl/CBACT01C.cbl:410` |

Not determinable from the export (open questions for operations and security):
- JES2 or JES3: no JES control statements in the JCL (for example `app/jcl/POSTTRAN.jcl:1` has only a JOB card). Assumed JES2 for the POC; ask operations.
- Sort product: `PGM=SORT` (`app/jcl/COMBTRAN.jcl:22`) could be DFSORT or SyncSort. Ask systems programmers.
- Security product: no RACF/ACF2/TSS in the export. Sign-on uses the application's own USRSEC file (`app/cbl/COSGN00C.cbl:212`). Ask security administration.

## Classified unknown members
| File | Class | Evidence |
|---|---|---|
| `app/data/ASCII/acctdata.txt` | Data: ASCII seed records, layout CVACT01Y (account, 300 bytes); used as GnuCOBOL input for phase 5 goldens | `app/data/ASCII/acctdata.txt:1` |
| `app/data/ASCII/carddata.txt` | Data: ASCII seed records, layout CVACT02Y (card, 150 bytes); used as GnuCOBOL input for phase 5 goldens | `app/data/ASCII/carddata.txt:1` |
| `app/data/ASCII/cardxref.txt` | Data: ASCII seed records, layout CVACT03Y (card/account xref, 50 bytes); used as GnuCOBOL input for phase 5 goldens | `app/data/ASCII/cardxref.txt:1` |
| `app/data/ASCII/custdata.txt` | Data: ASCII seed records, layout CVCUS01Y (customer, 500 bytes); used as GnuCOBOL input for phase 5 goldens | `app/data/ASCII/custdata.txt:1` |
| `app/data/ASCII/dailytran.txt` | Data: ASCII seed records, layout CVTRA06Y (daily transaction, 350 bytes); used as GnuCOBOL input for phase 5 goldens | `app/data/ASCII/dailytran.txt:1` |
| `app/data/ASCII/discgrp.txt` | Data: ASCII seed records, layout CVTRA02Y (disclosure group, 50 bytes); used as GnuCOBOL input for phase 5 goldens | `app/data/ASCII/discgrp.txt:1` |
| `app/data/ASCII/tcatbal.txt` | Data: ASCII seed records, layout CVTRA01Y (category balance, 50 bytes); used as GnuCOBOL input for phase 5 goldens | `app/data/ASCII/tcatbal.txt:1` |
| `app/data/ASCII/trancatg.txt` | Data: ASCII seed records, layout CVTRA04Y (transaction category, 60 bytes); used as GnuCOBOL input for phase 5 goldens | `app/data/ASCII/trancatg.txt:1` |
| `app/data/ASCII/trantype.txt` | Data: ASCII seed records, layout CVTRA03Y (transaction type, 60 bytes); used as GnuCOBOL input for phase 5 goldens | `app/data/ASCII/trantype.txt:1` |
| `app/data/EBCDIC/AWS.M2.CARDDEMO.DALYTRAN.PS.INIT` | Data: one-record initial daily-transaction file in EBCDIC used to prime DALYTRAN (control/seed data, no logic) | `app/data/EBCDIC/AWS.M2.CARDDEMO.DALYTRAN.PS.INIT:1` |

## Parse gaps
| File | What it is | Matters? | Evidence |
|---|---|---|---|
| `app/scheduler/CardDemo.ca7` | CA-7 LJOB listing; CLOSEFIL triggers jobs named CLOSEFIL1 and CLOSEFIL2 (9 characters, invalid CA-7 names) whose blocks are skipped | Low: both blocks describe re-runs of CLOSEFIL under other SCHIDs (031, 032); the job chain is otherwise read. Confirm with scheduling whether these are typos in the export | `app/scheduler/CardDemo.ca7:216` |
| `app/scheduler/CardDemo.ca7` | 208 "JOB INFORMATION" flag lines (maint-only, hold, prompts) recognised but not interpreted | Low for the POC; relevant for cutover (e.g. `JOB MARKED AS MAINT ONLY = Y`) | `app/scheduler/CardDemo.ca7:28` |

## Unresolved references
_The tool found 0 unresolved copybook or program references. The table lists the vendor/system references it separated and the dynamic targets (resolved in phase 2)._

| Reference | Type (missing / vendor / generated / dynamic) | Referenced from | Action / owner |
|---|---|---|---|
| DFHAID, DFHBMSCA | vendor (CICS-supplied copybooks) | `app/cbl/COSGN00C.cbl:57` | None; CICS SDFHCOB library. Online UI decision in phase 6 |
| CMQV, CMQGMOV, CMQPMOV, CMQMDV, CMQODV, CMQTML | vendor (IBM MQ copybooks) | `app/app-vsam-mq/cbl/COACCT01.cbl:87` | None; MQ SCSQCOBC library |
| CBLTDLI, CEE3ABD, CEEDAYS | vendor (IMS and LE runtime) | `app/app-authorization-ims-db2-mq/cbl/PAUDBLOD.CBL:244`, `app/cbl/CSUTLDTC.cbl:24` | None; reproduce semantics in Java where a scope needs them |
| MQOPEN, MQGET, MQPUT, MQPUT1, MQCLOSE | vendor (MQI) | `app/app-vsam-mq/cbl/CODATE01.cbl:182` | None |
| CDEMO-TO-PROGRAM | dynamic (XCTL target data-name set by literals before each XCTL) | `app/cbl/COMEN01C.cbl:97` | Resolved by the tool from MOVE literals; confirm in phase 2 |
| CCARD-NEXT-PROG | dynamic (XCTL in card list/detail) | `app/cbl/COCRDLIC.cbl:526` | Resolved by the tool; confirm in phase 2 |
| COMEN01C: CDEMO-MENU-OPT-PGMNAME | dynamic (menu option table of FILLER VALUEs, 11 entries incl. COPAUS0C) | `app/cpy/COMEN02Y.cpy:28`, `app/cpy/COMEN02Y.cpy:97` | Resolve in phase 2 into `graph/dynamic_targets.json` |
| COADM01C: CDEMO-ADMIN-OPT-PGMNAME | dynamic (admin menu table: COUSR00C-03C, COTRTLIC, COTRTUPC) | `app/cpy/COADM02Y.cpy:29`, `app/cpy/COADM02Y.cpy:53` | Resolve in phase 2 into `graph/dynamic_targets.json` |

## Programs referenced but missing
| Program | Referenced by | Likely cause | Action / owner |
|---|---|---|---|
| COCRDSEC | CICS transaction CDV1 and CSD DEFINE PROGRAM in group CARDDEMO | Transaction defined for a card-security program that was never shipped in the public sample; no XCTL/LINK reaches it | Ask the CardDemo owners; treat CDV1 as out of scope (no source) (`app/csd/CARDDEMO.CSD:388`, `app/csd/CARDDEMO.CSD:211`) |

## Programs with no inbound reference
| Program | Evidence searched | Verdict |
|---|---|---|
| CBTRN01C | Searched all JCL (`EXEC PGM`, PROCs, DFSRRC00/IKJEFT01 PARMs), both scheduler exports, the CSD and every CALL/LINK/XCTL: the only occurrences are in its own source. It reads DALYTRAN and validates against CARDXREF/ACCTDATA like the first half of CBTRN02C (`app/cbl/CBTRN01C.cbl:29`) | Not dead by proof, but not run by any job in the export: a predecessor of POSTTRAN's CBTRN02C kept as a utility. Out of scope until an owner confirms |

## Online entry points
| Transid | Program | Mapsets | Files / queues | Source |
|---|---|---|---|---|
| CPVD | COPAUS1C | COPAU01 | - | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:39` |
| CPVS | COPAUS0C | COPAU00 | ACCTDAT, CUSTDAT, CXACAIX | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:49` |
| CP00 | COPAUA0C | - (MQ-triggered or no map) | ACCTDAT, CCXREF, CUSTDAT | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:59` |
| CTLI | COTRTLIC | COTRTLI | - | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:25` |
| CTTU | COTRTUPC | COTRTUP | - | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:35` |
| CDRA | COACCT01 | - (MQ-triggered or no map) | ACCTDAT | `app/app-vsam-mq/csd/CRDDEMOM.csd:17` |
| CDRD | CODATE01 | - (MQ-triggered or no map) | - | `app/app-vsam-mq/csd/CRDDEMOM.csd:27` |
| CAUP | COACTUPC | COACTUP | ACCTDAT, CUSTDAT, CXACAIX | `app/csd/CARDDEMO.CSD:306` |
| CAVW | COACTVWC | COACTVW | ACCTDAT, CUSTDAT, CXACAIX | `app/csd/CARDDEMO.CSD:317` |
| CA00 | COADM01C | COADM01 | - | `app/csd/CARDDEMO.CSD:327` |
| CB00 | COBIL00C | COBIL00 | ACCTDAT, CXACAIX, TRANSACT | `app/csd/CARDDEMO.CSD:337` |
| CCDL | COCRDSLC | COCRDSL | CARDAIX, CARDDAT | `app/csd/CARDDEMO.CSD:347` |
| CCLI | COCRDLIC | COCRDLI | CARDDAT | `app/csd/CARDDEMO.CSD:357` |
| CCUP | COCRDUPC | COCRDUP | CARDDAT | `app/csd/CARDDEMO.CSD:367` |
| CC00 | COSGN00C | COSGN00 | USRSEC | `app/csd/CARDDEMO.CSD:378` |
| CDV1 | COCRDSEC (missing) | - (MQ-triggered or no map) | - | `app/csd/CARDDEMO.CSD:388` |
| CM00 | COMEN01C | COMEN01 | - | `app/csd/CARDDEMO.CSD:399` |
| CR00 | CORPT00C | CORPT00 | - | `app/csd/CARDDEMO.CSD:409` |
| CT00 | COTRN00C | COTRN00 | TRANSACT | `app/csd/CARDDEMO.CSD:419` |
| CT01 | COTRN01C | COTRN01 | TRANSACT | `app/csd/CARDDEMO.CSD:429` |
| CT02 | COTRN02C | COTRN02 | CCXREF, CXACAIX, TRANSACT | `app/csd/CARDDEMO.CSD:439` |
| CU00 | COUSR00C | COUSR00 | USRSEC | `app/csd/CARDDEMO.CSD:449` |
| CU01 | COUSR01C | COUSR01 | USRSEC | `app/csd/CARDDEMO.CSD:459` |
| CU02 | COUSR02C | COUSR02 | USRSEC | `app/csd/CARDDEMO.CSD:469` |
| CU03 | COUSR03C | COUSR03 | USRSEC | `app/csd/CARDDEMO.CSD:479` |

MQ-triggered: CP00 (COPAUA0C), CDRA (COACCT01) and CDRD (CODATE01) start from the CICS trigger monitor with the queue name taken from the trigger message (`app/app-vsam-mq/cbl/COACCT01.cbl:197`). TD queue CSSL is the CICS-supplied log queue (not defined in the CSD by design); JOBS is the internal-reader TDQ that CORPT00C writes to submit the report job (`app/cbl/CORPT00C.cbl:517`).

## Batch jobs and schedule
| Job | Programs | Utilities / control cards | Runs after | Source |
|---|---|---|---|---|
| CBPAUP0J | CBPAUP0C | DFSRRC00 | CLOSEFIL (CA-7 trigger) | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:1` |
| DBPAUTP0 | DFSURGU0 | DFSRRC00, IEFBR14 | not scheduled | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:1` |
| LOADPADB | PAUDBLOD | DFSRRC00 | not scheduled | `app/app-authorization-ims-db2-mq/jcl/LOADPADB.JCL:1` |
| UNLDGSAM | DBUNLDGS | DFSRRC00 | not scheduled | `app/app-authorization-ims-db2-mq/jcl/UNLDGSAM.JCL:1` |
| UNLDPADB | PAUDBUNL | DFSRRC00, IEFBR14 | not scheduled | `app/app-authorization-ims-db2-mq/jcl/UNLDPADB.JCL:1` |
| CREADB2 | DSNTEP4, DSNTIAD | IEFBR14, IKJEFT01 | not scheduled | `app/app-transaction-type-db2/jcl/CREADB21.jcl:1` |
| MNTTRDB2 | COBTUPDT | IKJEFT01 | not scheduled | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:1` |
| TRANEXTR | DSNTIAUL | IEBGENER, IEFBR14, IKJEFT01 | MNTTRDB2 (Control-M WEEKLY-TransactionTypesDBRefresh) | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:1` |
| ACCTFILE | - (utility only) | IDCAMS | not scheduled | `app/jcl/ACCTFILE.jcl:1` |
| CARDFILE | - (utility only) | IDCAMS, SDSF | not scheduled | `app/jcl/CARDFILE.jcl:1` |
| CBADMCDJ | - (utility only) | DFHCSDUP | not scheduled | `app/jcl/CBADMCDJ.jcl:1` |
| CBEXPORT | CBEXPORT | IDCAMS | not scheduled | `app/jcl/CBEXPORT.jcl:1` |
| CBIMPORT | CBIMPORT | - | not scheduled | `app/jcl/CBIMPORT.jcl:1` |
| CLOSEFIL | - (utility only) | SDSF | MNTTRDB2 (Control-M WEEKLY-DisclosureGroupsRefresh), OPENFIL (CA-7 trigger), WAITSTEP (CA-7 trigger) | `app/jcl/CLOSEFIL.jcl:1` |
| COMBTRAN | - (utility only) | IDCAMS, SORT | not scheduled | `app/jcl/COMBTRAN.jcl:1` |
| CREASTMT | CBSTM03A | IDCAMS, IEFBR14, SORT | CLOSEFIL (CA-7 trigger) | `app/jcl/CREASTMT.JCL:1` |
| CUSTFILE | - (utility only) | IDCAMS, SDSF | not scheduled | `app/jcl/CUSTFILE.jcl:1` |
| DALYREJS | - (utility only) | IDCAMS | not scheduled | `app/jcl/DALYREJS.jcl:1` |
| DEFCUST | - (utility only) | IDCAMS | not scheduled | `app/jcl/DEFCUST.jcl:1` |
| DEFGDGB | - (utility only) | IDCAMS | not scheduled | `app/jcl/DEFGDGB.jcl:1` |
| DEFGDGD | - (utility only) | IDCAMS, IEBGENER | not scheduled | `app/jcl/DEFGDGD.jcl:1` |
| DISCGRP | - (utility only) | IDCAMS | not scheduled | `app/jcl/DISCGRP.jcl:1` |
| DUSRSECJ | - (utility only) | IDCAMS, IEBGENER, IEFBR14 | not scheduled | `app/jcl/DUSRSECJ.jcl:1` |
| ESDSRRDS | - (utility only) | IDCAMS, IEBGENER, IEFBR14 | not scheduled | `app/jcl/ESDSRRDS.jcl:1` |
| FTPJCLS | - (utility only) | FTP | not scheduled | `app/jcl/FTPJCL.JCL:1` |
| INTCALC | CBACT04C | - | not scheduled | `app/jcl/INTCALC.jcl:1` |
| INTRDRJ1 | - (utility only) | IDCAMS, IEBGENER | not scheduled | `app/jcl/INTRDRJ1.JCL:1` |
| INTRDRJ2 | - (utility only) | IDCAMS | not scheduled | `app/jcl/INTRDRJ2.JCL:1` |
| OPENFIL | - (utility only) | SDSF | WAITSTEP (CA-7 trigger) | `app/jcl/OPENFIL.jcl:1` |
| POSTTRAN | CBTRN02C | - | CBPAUP0J (CA-7 trigger) | `app/jcl/POSTTRAN.jcl:1` |
| PRTCATBL | - (utility only) | IEFBR14, SORT | CLOSEFIL (CA-7 trigger) | `app/jcl/PRTCATBL.jcl:1` |
| READACCT | CBACT01C | IEFBR14 | CLOSEFIL (CA-7 trigger) | `app/jcl/READACCT.jcl:1` |
| READCARD | CBACT02C | - | READACCT (CA-7 trigger) | `app/jcl/READCARD.jcl:1` |
| READCUST | CBCUS01C | - | READCARD (CA-7 trigger) | `app/jcl/READCUST.jcl:1` |
| READXREF | CBACT03C | - | READCUST (CA-7 trigger) | `app/jcl/READXREF.jcl:1` |
| REPTFILE | - (utility only) | IDCAMS | not scheduled | `app/jcl/REPTFILE.jcl:1` |
| TCATBALF | - (utility only) | IDCAMS | not scheduled | `app/jcl/TCATBALF.jcl:1` |
| TRANBKP | - (utility only) | IDCAMS | not scheduled | `app/jcl/TRANBKP.jcl:1` |
| TRANCATG | - (utility only) | IDCAMS | not scheduled | `app/jcl/TRANCATG.jcl:1` |
| TRANFILE | - (utility only) | IDCAMS, SDSF | not scheduled | `app/jcl/TRANFILE.jcl:1` |
| TRANIDX | - (utility only) | IDCAMS | not scheduled | `app/jcl/TRANIDX.jcl:1` |
| TRANREPT | CBTRN03C | SORT | not scheduled | `app/jcl/TRANREPT.jcl:1` |
| TRANTYPE | - (utility only) | IDCAMS | CLOSEFIL (CA-7 trigger) | `app/jcl/TRANTYPE.jcl:1` |
| TXT2PDF1 | - (utility only) | IKJEFT1B | CREASTMT (CA-7 trigger) | `app/jcl/TXT2PDF1.JCL:1` |
| WAITSTEP | COBSWAIT | - | POSTTRAN (CA-7 trigger), PRTCATBL (CA-7 trigger), READXREF (CA-7 trigger), TCATBALF (CA-7 trigger), TRANCATG (CA-7 trigger), TRANTYPE (CA-7 trigger), TXT2PDF1 (CA-7 trigger) | `app/jcl/WAITSTEP.jcl:1` |
| XREFFILE | - (utility only) | IDCAMS | not scheduled | `app/jcl/XREFFILE.jcl:1` |
| REPROC | - (utility only) | IDCAMS | not scheduled | `app/proc/REPROC.prc:1` |
| REPROC | CBTRN03C | SORT | not scheduled | `app/proc/TRANREPT.prc:1` |

Note: `INVENTORY.md`'s Scheduler table merges edges across schedulers by job name. CA-7 CLOSEFIL shows MNTTRDB2, OPENFIL, WAITSTEP: OPENFIL and WAITSTEP are real CA-7 triggers into CLOSEFIL (for example `app/scheduler/CardDemo.ca7:303`), but MNTTRDB2 comes from the WEEKLY-DisclosureGroupsRefresh Control-M copy (`app/scheduler/CardDemo.controlm:33`). The table above labels each edge with its scheduler. CA-7 and Control-M here are two alternative schedules of the same jobs; cutover uses one.

## Data stores and users
| Store | Type | Definition | Programs (read/write) | Jobs |
|---|---|---|---|---|
| AWS.M2.CARDDEMO.ACCTDATA.ARRYPS | sequential | `app/jcl/READACCT.jcl:25` | CBACT01C | READACCT |
| AWS.M2.CARDDEMO.ACCTDATA.IMPORT | sequential | `app/jcl/CBIMPORT.jcl:38` | CBIMPORT | CBIMPORT |
| AWS.M2.CARDDEMO.ACCTDATA.PS | sequential | `app/jcl/ACCTFILE.jcl:56` | - | ACCTFILE |
| AWS.M2.CARDDEMO.ACCTDATA.PSCOMP | sequential | `app/jcl/READACCT.jcl:23` | CBACT01C | READACCT |
| AWS.M2.CARDDEMO.ACCTDATA.VBPS | sequential | `app/jcl/READACCT.jcl:27` | CBACT01C | READACCT |
| AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS | vsam/idcams | `app/jcl/ACCTFILE.jcl:25` | CBACT01C, CBACT04C, CBEXPORT, CBTRN02C, COACCT01, COACTUPC, COACTVWC, COBIL00C, COPAUA0C, COPAUS0C | ACCTFILE, CBEXPORT, CREASTMT, INTCALC, POSTTRAN, READACCT |
| AWS.M2.CARDDEMO.CARDDATA.PS | sequential | `app/jcl/CARDFILE.jcl:70` | - | CARDFILE |
| AWS.M2.CARDDEMO.CARDDATA.VSAM.AIX.PATH | vsam path | `app/catlg/LISTCAT.txt:150` | COCRDSLC | - |
| AWS.M2.CARDDEMO.CARDDATA.VSAM.KSDS | vsam/idcams | `app/jcl/CARDFILE.jcl:36` | CBACT02C, CBEXPORT, COCRDLIC, COCRDSLC, COCRDUPC | CARDFILE, CBEXPORT, READCARD |
| AWS.M2.CARDDEMO.CARDXREF.IMPORT | sequential | `app/jcl/CBIMPORT.jcl:43` | CBIMPORT | CBIMPORT |
| AWS.M2.CARDDEMO.CARDXREF.PS | sequential | `app/jcl/XREFFILE.jcl:59` | - | XREFFILE |
| AWS.M2.CARDDEMO.CARDXREF.VSAM.AIX.PATH | vsam path | `app/catlg/LISTCAT.txt:351` | COACTUPC, COACTVWC, COBIL00C, COPAUS0C, COTRN02C | INTCALC |
| AWS.M2.CARDDEMO.CARDXREF.VSAM.KSDS | vsam/idcams | `app/jcl/XREFFILE.jcl:25` | CBACT03C, CBACT04C, CBEXPORT, CBTRN02C, CBTRN03C, COPAUA0C, COTRN02C | CBEXPORT, CREASTMT, INTCALC, POSTTRAN, READXREF, TRANREPT, XREFFILE |
| AWS.M2.CARDDEMO.CNTL | sequential | `app/app-transaction-type-db2/jcl/CREADB21.jcl:46` | - | CREADB2, PRTCATBL, TRANBKP, TRANREPT |
| AWS.M2.CARDDEMO.CUSTDATA.IMPORT | sequential | `app/jcl/CBIMPORT.jcl:33` | CBIMPORT | CBIMPORT |
| AWS.M2.CARDDEMO.CUSTDATA.PS | sequential | `app/jcl/CUSTFILE.jcl:66` | - | CUSTFILE |
| AWS.M2.CARDDEMO.CUSTDATA.VSAM.KSDS | vsam/idcams | `app/jcl/CUSTFILE.jcl:35` | CBCUS01C, CBEXPORT, COACTUPC, COACTVWC, COPAUA0C, COPAUS0C | CBEXPORT, CREASTMT, CUSTFILE, READCUST |
| AWS.M2.CARDDEMO.DALYREJS | gdg base | `app/catlg/LISTCAT.txt:684` | CBTRN02C | POSTTRAN |
| AWS.M2.CARDDEMO.DALYTRAN.PS | sequential | `app/jcl/POSTTRAN.jcl:30` | CBTRN02C | POSTTRAN |
| AWS.M2.CARDDEMO.DALYTRAN.PS.INIT | sequential | `app/jcl/TRANFILE.jcl:69` | - | TRANFILE |
| AWS.M2.CARDDEMO.DATEPARM | sequential | `app/jcl/TRANREPT.jcl:73` | CBTRN03C | TRANREPT |
| AWS.M2.CARDDEMO.DBRMLIB | sequential | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:25` | - | MNTTRDB2 |
| AWS.M2.CARDDEMO.DISCGRP.BKUP | gdg base | `app/jcl/DEFGDGD.jcl:73` | - | DEFGDGD |
| AWS.M2.CARDDEMO.DISCGRP.PS | sequential | `app/jcl/DEFGDGD.jcl:85` | - | DEFGDGD, DISCGRP |
| AWS.M2.CARDDEMO.DISCGRP.VSAM.KSDS | vsam/idcams | `app/jcl/DISCGRP.jcl:25` | CBACT04C | DISCGRP, INTCALC |
| AWS.M2.CARDDEMO.ESDSRRDS.PS | sequential | `app/jcl/ESDSRRDS.jcl:26` | - | ESDSRRDS |
| AWS.M2.CARDDEMO.EXPORT.DATA | vsam/idcams | `app/jcl/CBEXPORT.jcl:27` | CBEXPORT, CBIMPORT | CBEXPORT, CBIMPORT |
| AWS.M2.CARDDEMO.IMPORT.ERRORS | sequential | `app/jcl/CBIMPORT.jcl:56` | CBIMPORT | CBIMPORT |
| AWS.M2.CARDDEMO.IMSDATA.DBPAUTP0 | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:9` | - | DBPAUTP0 |
| AWS.M2.CARDDEMO.JCL | sequential | `app/jcl/INTRDRJ1.JCL:17` | - | INTRDRJ1 |
| AWS.M2.CARDDEMO.LOADLIB | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:19` | - | CBEXPORT, CBIMPORT, CREASTMT, DBPAUTP0, INTCALC, LOADPADB, MNTTRDB2, POSTTRAN, READACCT, READCARD, READCUST, READXREF, TRANREPT, UNLDGSAM, UNLDPADB, WAITSTEP |
| AWS.M2.CARDDEMO.PAUTDB.CHILD.FILEO | sequential | `app/app-authorization-ims-db2-mq/jcl/LOADPADB.JCL:38` | PAUDBLOD, PAUDBUNL | LOADPADB, UNLDPADB |
| AWS.M2.CARDDEMO.PAUTDB.CHILD.GSAM | sequential | `app/app-authorization-ims-db2-mq/jcl/UNLDGSAM.JCL:39` | - | UNLDGSAM |
| AWS.M2.CARDDEMO.PAUTDB.ROOT.FILEO | sequential | `app/app-authorization-ims-db2-mq/jcl/LOADPADB.JCL:36` | PAUDBLOD, PAUDBUNL | LOADPADB, UNLDPADB |
| AWS.M2.CARDDEMO.PAUTDB.ROOT.GSAM | sequential | `app/app-authorization-ims-db2-mq/jcl/UNLDGSAM.JCL:36` | - | UNLDGSAM |
| AWS.M2.CARDDEMO.STATEMNT.HTML | sequential | `app/jcl/CREASTMT.JCL:67` | CBSTM03A | CREASTMT |
| AWS.M2.CARDDEMO.STATEMNT.PS | sequential | `app/jcl/CREASTMT.JCL:72` | CBSTM03A | CREASTMT, TXT2PDF1 |
| AWS.M2.CARDDEMO.SYSTRAN | gdg base | `app/catlg/LISTCAT.txt:1098` | CBACT04C | COMBTRAN, INTCALC |
| AWS.M2.CARDDEMO.TCATBALF.BKUP | gdg base | `app/catlg/LISTCAT.txt:1202` | - | PRTCATBL |
| AWS.M2.CARDDEMO.TCATBALF.PS | sequential | `app/jcl/TCATBALF.jcl:56` | - | TCATBALF |
| AWS.M2.CARDDEMO.TCATBALF.REPT | sequential | `app/jcl/PRTCATBL.jcl:22` | - | PRTCATBL |
| AWS.M2.CARDDEMO.TCATBALF.VSAM.KSDS | vsam/idcams | `app/jcl/TCATBALF.jcl:25` | CBACT04C, CBTRN02C | INTCALC, POSTTRAN, PRTCATBL, TCATBALF |
| AWS.M2.CARDDEMO.TRANCATG.PS | sequential | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:45` | - | DEFGDGD, TRANCATG, TRANEXTR |
| AWS.M2.CARDDEMO.TRANCATG.PS.BKUP | gdg base | `app/jcl/DEFGDGD.jcl:50` | - | DEFGDGD, TRANEXTR |
| AWS.M2.CARDDEMO.TRANCATG.VSAM.KSDS | vsam/idcams | `app/jcl/TRANCATG.jcl:25` | CBTRN03C | TRANCATG, TRANREPT |
| AWS.M2.CARDDEMO.TRANREPT | gdg base | `app/catlg/LISTCAT.txt:1527` | CBTRN03C | TRANREPT |
| AWS.M2.CARDDEMO.TRANSACT.BKUP | gdg base | `app/catlg/LISTCAT.txt:1631` | - | COMBTRAN, TRANBKP, TRANREPT |
| AWS.M2.CARDDEMO.TRANSACT.COMBINED | gdg base | `app/catlg/LISTCAT.txt:2919` | - | COMBTRAN |
| AWS.M2.CARDDEMO.TRANSACT.DALY | gdg base | `app/catlg/LISTCAT.txt:3021` | CBTRN03C | TRANREPT |
| AWS.M2.CARDDEMO.TRANSACT.IMPORT | sequential | `app/jcl/CBIMPORT.jcl:48` | CBIMPORT | CBIMPORT |
| AWS.M2.CARDDEMO.TRANSACT.VSAM.KSDS | vsam/idcams | `app/jcl/TRANBKP.jcl:40` | CBEXPORT, CBTRN02C, COBIL00C, COTRN00C, COTRN01C, COTRN02C | CBEXPORT, COMBTRAN, CREASTMT, POSTTRAN, TRANBKP, TRANFILE, TRANREPT |
| AWS.M2.CARDDEMO.TRANTYPE.BKUP | gdg base | `app/jcl/DEFGDGD.jcl:27` | - | DEFGDGD, TRANEXTR |
| AWS.M2.CARDDEMO.TRANTYPE.PS | sequential | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:34` | - | DEFGDGD, TRANEXTR, TRANTYPE |
| AWS.M2.CARDDEMO.TRANTYPE.VSAM.KSDS | vsam/idcams | `app/jcl/TRANTYPE.jcl:25` | CBTRN03C | TRANREPT, TRANTYPE |
| AWS.M2.CARDDEMO.TRXFL.SEQ | vsam/idcams | `app/jcl/CREASTMT.JCL:25` | - | CREASTMT |
| AWS.M2.CARDDEMO.TRXFL.VSAM.KSDS | vsam/idcams | `app/jcl/CREASTMT.JCL:26` | - | CREASTMT |
| AWS.M2.CARDDEMO.USRSEC.PS | sequential | `app/jcl/DUSRSECJ.jcl:25` | - | DUSRSECJ |
| AWS.M2.CARDDEMO.USRSEC.VSAM.ESDS | vsam/idcams | `app/jcl/ESDSRRDS.jcl:63` | - | ESDSRRDS |
| AWS.M2.CARDDEMO.USRSEC.VSAM.KSDS | vsam/idcams | `app/jcl/DUSRSECJ.jcl:62` | COSGN00C, COUSR00C, COUSR01C, COUSR02C, COUSR03C | DUSRSECJ |
| AWS.M2.CARDDEMO.USRSEC.VSAM.RRDS | vsam/idcams | `app/jcl/ESDSRRDS.jcl:97` | - | ESDSRRDS |
| AWS.M2.CARDEMO.FTP.TEST | sequential | `app/jcl/INTRDRJ1.JCL:8` | - | INTRDRJ1 |
| AWS.M2.CARDEMO.FTP.TEST.BKUP | sequential | `app/jcl/INTRDRJ1.JCL:9` | - | INTRDRJ1, INTRDRJ2 |
| AWS.M2.CARDEMO.FTP.TEST.BKUP.INTRDR | sequential | `app/jcl/INTRDRJ2.JCL:10` | - | INTRDRJ2 |
| AWS.M2.LBD.TXT2PDF.EXEC | sequential | `app/jcl/TXT2PDF1.JCL:31` | - | TXT2PDF1 |
| AWS.M2.LBD.TXT2PDF.LOAD | sequential | `app/jcl/TXT2PDF1.JCL:28` | - | TXT2PDF1 |
| IMS.DBDLIB | sequential | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:34` | - | CBPAUP0J |
| IMS.PROCLIB | sequential | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:29` | - | CBPAUP0J |
| IMS.PSBLIB | sequential | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:33` | - | CBPAUP0J |
| IMS.SDFSRESL | sequential | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:26` | - | CBPAUP0J |
| INPFILE | sequential | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:27` | COBTUPDT | MNTTRDB2 |
| OEM.CICSTS.DFHCSD | sequential | `app/jcl/CBADMCDJ.jcl:30` | - | CBADMCDJ |
| OEM.CICSTS.V05R06M0.CICS.SDFHLOAD | sequential | `app/jcl/CBADMCDJ.jcl:29` | - | CBADMCDJ |
| OEM.DB2.DAZ1.RUNLIB.LOAD | sequential | `app/app-transaction-type-db2/jcl/CREADB21.jcl:53` | - | CREADB2, TRANEXTR |
| OEM.DB2.DAZ1.SDSNEXIT | sequential | `app/app-transaction-type-db2/jcl/CREADB21.jcl:41` | - | CREADB2, MNTTRDB2 |
| OEM.IMS.IMSP.DBDLIB | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:22` | - | DBPAUTP0, LOADPADB, UNLDGSAM, UNLDPADB |
| OEM.IMS.IMSP.PAUTHDB | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:31` | - | DBPAUTP0, UNLDGSAM, UNLDPADB |
| OEM.IMS.IMSP.PAUTHDBX | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:32` | - | DBPAUTP0, UNLDGSAM, UNLDPADB |
| OEM.IMS.IMSP.PSBLIB | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:21` | - | DBPAUTP0, LOADPADB, UNLDGSAM, UNLDPADB |
| OEM.IMS.IMSP.RECON1 | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:40` | - | DBPAUTP0 |
| OEM.IMS.IMSP.RECON2 | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:41` | - | DBPAUTP0 |
| OEM.IMS.IMSP.RECON3 | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:42` | - | DBPAUTP0 |
| OEMA.DB2.VERSIONA.SDSNLOAD | sequential | `app/app-transaction-type-db2/jcl/CREADB21.jcl:42` | - | CREADB2, MNTTRDB2, TRANEXTR |
| OEMA.IMS.IMSP.SDFSRESL | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:18` | - | DBPAUTP0, LOADPADB, UNLDGSAM, UNLDPADB |
| OEMA.IMS.IMSP.SDFSRESL.V151 | sequential | `app/app-authorization-ims-db2-mq/jcl/LOADPADB.JCL:29` | - | LOADPADB, UNLDGSAM, UNLDPADB |
| OEMPP.IMS.V15R01MB.PROCLIB | sequential | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:33` | - | DBPAUTP0, LOADPADB, UNLDGSAM, UNLDPADB |
| XXXXXXXX.PROD.LOADLIB | sequential | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:27` | - | CBPAUP0J |
| AUTHFRDS | Db2 table | `app/app-authorization-ims-db2-mq/cbl/COPAUS2C.cbl:141` | COPAUS2C INSERT, COPAUS2C UPDATE | - |
| TRANSACTION_TYPE | Db2 table | `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:137` | COBTUPDT DELETE, COBTUPDT INSERT, COBTUPDT UPDATE, COTRTLIC CURSOR, COTRTLIC DELETE, COTRTLIC SELECT, COTRTLIC UPDATE, COTRTUPC DELETE, COTRTUPC INSERT, COTRTUPC SELECT, COTRTUPC UPDATE, CREADB2, TRANEXTR | CREADB2, TRANEXTR |
| TRANSACTION_TYPE_CATEGORY | Db2 table | `app/app-transaction-type-db2/ctl/DB2CREAT.ctl:75` | CREADB2, TRANEXTR | CREADB2, TRANEXTR |
| DBPAUTP0 (PAUTSUM0 > PAUTDTL1) | IMS HIDAM | `app/app-authorization-ims-db2-mq/ims/DBPAUTP0.dbd:18`, `app/app-authorization-ims-db2-mq/ims/DBPAUTP0.dbd:28` | CBPAUP0C (GN/GNP/DLET), PAUDBLOD (ISRT), PAUDBUNL (GN), COPAUA0C, COPAUS0C, COPAUS1C | CBPAUP0J, LOADPADB, UNLDPADB, DBPAUTP0 |
| PASFLDBD, PADFLDBD | IMS GSAM | `app/app-authorization-ims-db2-mq/ims/PASFLDBD.DBD:22` | DBUNLDGS | UNLDGSAM |
| Reply / error queues (names from trigger message and constants) | MQ queue | `app/app-vsam-mq/cbl/COACCT01.cbl:197` | COACCT01, CODATE01 (GET request, PUT reply); COPAUA0C | - |
| CSSL, JOBS | CICS TD queue | `app/cbl/CORPT00C.cbl:517` | COPAUA0C (WRITEQ CSSL), CORPT00C (WRITEQ JOBS) | - |

## Shared copybooks
| Copybook | Programs | Files / datasets it describes | Source |
|---|---|---|---|
| CIPAUDTY | 8 (CBPAUP0C, COPAUA0C, COPAUS0C, COPAUS1C, COPAUS2C, DBUNLDGS, ...) | - | `app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl:121` |
| CIPAUSMY | 7 (CBPAUP0C, COPAUA0C, COPAUS0C, COPAUS1C, DBUNLDGS, PAUDBLOD, ...) | - | `app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl:117` |
| CMQGMOV | 3 (COACCT01, CODATE01, COPAUA0C) | not in export (vendor) | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:170` |
| CMQMDV | 3 (COACCT01, CODATE01, COPAUA0C) | not in export (vendor) | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:152` |
| CMQODV | 3 (COACCT01, CODATE01, COPAUA0C) | not in export (vendor) | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:149` |
| CMQPMOV | 3 (COACCT01, CODATE01, COPAUA0C) | not in export (vendor) | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:167` |
| CMQTML | 3 (COACCT01, CODATE01, COPAUA0C) | not in export (vendor) | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:164` |
| CMQV | 3 (COACCT01, CODATE01, COPAUA0C) | not in export (vendor) | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:161` |
| COCOM01Y | 21 (COACTUPC, COACTVWC, COADM01C, COBIL00C, COCRDLIC, COCRDSLC, ...) | - | `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:116` |
| COTTL01Y | 21 (COACTUPC, COACTVWC, COADM01C, COBIL00C, COCRDLIC, COCRDSLC, ...) | - | `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:132` |
| CSDAT01Y | 21 (COACTUPC, COACTVWC, COADM01C, COBIL00C, COCRDLIC, COCRDSLC, ...) | - | `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:135` |
| CSMSG01Y | 21 (COACTUPC, COACTVWC, COADM01C, COBIL00C, COCRDLIC, COCRDSLC, ...) | - | `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:138` |
| CSMSG02Y | 7 (COACTUPC, COACTVWC, COCRDSLC, COCRDUPC, COPAUS0C, COPAUS1C, ...) | - | `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:141` |
| CSSETATY | 2 (COACTUPC, COTRTUPC) | - | `app/app-transaction-type-db2/cbl/COTRTUPC.cbl:1358` |
| CSSTRPFY | 7 (COACTUPC, COACTVWC, COCRDLIC, COCRDSLC, COCRDUPC, COTRTLIC, ...) | - | `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:2060` |
| CSUSR01Y | 14 (COACTUPC, COACTVWC, COADM01C, COCRDLIC, COCRDSLC, COCRDUPC, ...) | - | `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:485` |
| CSUTLDWY | 2 (COACTUPC, COTRTUPC) | - | `app/app-transaction-type-db2/cbl/COTRTUPC.cbl:76` |
| CVACT01Y | 14 (CBACT01C, CBACT04C, CBEXPORT, CBIMPORT, CBSTM03A, CBTRN01C, ...) | AWS.M2.CARDDEMO.ACCTDATA.IMPORT, AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:206` |
| CVACT02Y | 10 (CBACT02C, CBEXPORT, CBIMPORT, CBTRN01C, COACTVWC, COCRDLIC, ...) | AWS.M2.CARDDEMO.CARDDATA.VSAM.KSDS | `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:147` |
| CVACT03Y | 14 (CBACT03C, CBACT04C, CBEXPORT, CBIMPORT, CBSTM03A, CBTRN01C, ...) | AWS.M2.CARDDEMO.CARDXREF.IMPORT, AWS.M2.CARDDEMO.CARDXREF.VSAM.KSDS | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:203` |
| CVCRD01Y | 7 (COACTUPC, COACTVWC, COCRDLIC, COCRDSLC, COCRDUPC, COTRTLIC, ...) | - | `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:327` |
| CVCUS01Y | 10 (CBCUS01C, CBEXPORT, CBIMPORT, CBTRN01C, COACTUPC, COACTVWC, ...) | AWS.M2.CARDDEMO.CUSTDATA.IMPORT, AWS.M2.CARDDEMO.CUSTDATA.VSAM.KSDS | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:209` |
| CVEXPORT | 2 (CBEXPORT, CBIMPORT) | - | `app/cbl/CBEXPORT.cbl:96` |
| CVTRA01Y | 2 (CBACT04C, CBTRN02C) | - | `app/cbl/CBACT04C.cbl:97` |
| CVTRA05Y | 11 (CBACT04C, CBEXPORT, CBIMPORT, CBTRN01C, CBTRN02C, CBTRN03C, ...) | AWS.M2.CARDDEMO.TRANSACT.IMPORT, AWS.M2.CARDDEMO.TRANSACT.VSAM.KSDS | `app/cbl/CBACT04C.cbl:117` |
| CVTRA06Y | 2 (CBTRN01C, CBTRN02C) | - | `app/cbl/CBTRN01C.cbl:99` |
| DCLTRTYP | 3 (COBTUPDT, COTRTLIC, COTRTUPC) | - | `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:54` |
| DFHAID | 21 (COACTUPC, COACTVWC, COADM01C, COBIL00C, COCRDLIC, COCRDSLC, ...) | not in export (vendor) | `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:168` |
| DFHBMSCA | 21 (COACTUPC, COACTVWC, COADM01C, COBIL00C, COCRDLIC, COCRDSLC, ...) | not in export (vendor) | `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:169` |
| IMSFUNCS | 3 (DBUNLDGS, PAUDBLOD, PAUDBUNL) | - | `app/app-authorization-ims-db2-mq/cbl/DBUNLDGS.CBL:136` |
| PAUTBPCB | 3 (DBUNLDGS, PAUDBLOD, PAUDBUNL) | - | `app/app-authorization-ims-db2-mq/cbl/DBUNLDGS.CBL:154` |

## Build and runtime options
_No CBL/PROCESS cards, compile, link-edit or BIND steps are in the export (`build_options: 0`). The only option-like members are Db2 SYSTSIN cards and JOB-card parameters. TRUNC, ARITH, NUMPROC and DYNAM are therefore unknown; GnuCOBOL goldens use `-std=ibm` and the difference is a parity caveat._

| Option set | Applies to | Behaviour impact | Source |
|---|---|---|---|
| DSN SYSTEM(DAZ1) RUN DSNTEP4 PARMS('/ALIGN(LHS) MIXED') | CREADB2 job (DDL and seed SQL) | None on application arithmetic; Db2 subsystem name is environment-specific | `app/app-transaction-type-db2/ctl/DB2TEP41.ctl:16` |
| FREE PLAN/PACKAGE | CREADB2 job (clean-up) | None at run time; bind options for COTRTLIC/COTRTUPC/COBTUPDT are absent from the export (ask DBA) | `app/app-transaction-type-db2/ctl/DB2FREE.ctl:16` |
| JOB REGION=0M, CLASS/MSGCLASS | IMS BMP jobs | None on results | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:1` |

## Programs by complexity
_Rule from the inventory skill: Low < 500 LOC and no REDEFINES/ALTER; High > 2,000 LOC, heavy REDEFINES, OCCURS DEPENDING ON, ALTER or IMS; otherwise Medium. `commarea_odo` is the CICS `DEPENDING ON EIBCALEN` idiom and is not counted as ODO._

| Program | Runtime | LOC | Complexity | Why |
|---|---|---|---|---|
| COACTUPC | online (CICS) | 3368 | High | 3368 LOC; REDEFINES x43 (`app/cbl/COACTUPC.cbl:22`) |
| COTRTLIC | online (CICS) | 1597 | High | REDEFINES x12 (`app/app-transaction-type-db2/cbl/COTRTLIC.cbl:25`) |
| COTRTUPC | online (CICS) | 1241 | Medium | 1241 LOC, REDEFINES x2 (`app/app-transaction-type-db2/cbl/COTRTUPC.cbl:22`) |
| COCRDUPC | online (CICS) | 1194 | Medium | 1194 LOC, REDEFINES x8 (`app/cbl/COCRDUPC.cbl:23`) |
| COCRDLIC | online (CICS) | 1093 | Medium | 1093 LOC, REDEFINES x6 (`app/cbl/COCRDLIC.cbl:26`) |
| COPAUS0C | online (CICS) | 792 | High | IMS DL/I (`app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:23`) |
| CBSTM03A | batch | 784 | High | ALTER x4 (`app/cbl/CBSTM03A.CBL:2`) |
| COPAUA0C | online (CICS) | 771 | High | IMS DL/I (`app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:23`) |
| COACTVWC | online (CICS) | 703 | Medium | 703 LOC, REDEFINES x2 (`app/cbl/COACTVWC.cbl:22`) |
| COCRDSLC | online (CICS) | 642 | Medium | 642 LOC, REDEFINES x6 (`app/cbl/COCRDSLC.cbl:23`) |
| CBTRN02C | batch | 619 | Medium | 619 LOC, REDEFINES x2 (`app/cbl/CBTRN02C.cbl:23`) |
| COTRN02C | online (CICS) | 614 | Medium | 614 LOC (`app/cbl/COTRN02C.cbl:23`) |
| CBACT04C | batch | 552 | Medium | 552 LOC, REDEFINES x2 (`app/cbl/CBACT04C.cbl:23`) |
| CBTRN03C | batch | 545 | Medium | 545 LOC, REDEFINES x1 (`app/cbl/CBTRN03C.cbl:23`) |
| COUSR00C | online (CICS) | 531 | Medium | 531 LOC (`app/cbl/COUSR00C.cbl:23`) |
| COTRN00C | online (CICS) | 529 | Medium | 529 LOC (`app/cbl/COTRN00C.cbl:23`) |
| COACCT01 | online (CICS) | 500 | Medium | 500 LOC, REDEFINES x2 (`app/app-vsam-mq/cbl/COACCT01.cbl:2`) |
| CORPT00C | online (CICS) | 498 | Medium | 498 LOC, REDEFINES x1 (`app/cbl/CORPT00C.cbl:24`) |
| COPAUS1C | online (CICS) | 461 | High | IMS DL/I (`app/app-authorization-ims-db2-mq/cbl/COPAUS1C.cbl:23`) |
| COBIL00C | online (CICS) | 420 | Low | 420 LOC, no REDEFINES/ALTER (`app/cbl/COBIL00C.cbl:24`) |
| CBTRN01C | batch | 415 | Medium | 415 LOC, REDEFINES x1 (`app/cbl/CBTRN01C.cbl:23`) |
| CODATE01 | online (CICS) | 409 | Low | 409 LOC, no REDEFINES/ALTER (`app/app-vsam-mq/cbl/CODATE01.cbl:2`) |
| CBEXPORT | batch | 396 | Low | 396 LOC, no REDEFINES/ALTER (`app/cbl/CBEXPORT.cbl:2`) |
| CBACT01C | batch | 358 | Medium | 358 LOC, REDEFINES x2 (`app/cbl/CBACT01C.cbl:23`) |
| CBIMPORT | batch | 337 | Low | 337 LOC, no REDEFINES/ALTER (`app/cbl/CBIMPORT.cbl:2`) |
| COUSR02C | online (CICS) | 303 | Low | 303 LOC, no REDEFINES/ALTER (`app/cbl/COUSR02C.cbl:23`) |
| CBPAUP0C | batch | 266 | High | IMS DL/I (`app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl:23`) |
| PAUDBLOD | batch | 251 | High | IMS DL/I (`app/app-authorization-ims-db2-mq/cbl/PAUDBLOD.CBL:18`) |
| COUSR03C | online (CICS) | 251 | Low | 251 LOC, no REDEFINES/ALTER (`app/cbl/COUSR03C.cbl:23`) |
| COTRN01C | online (CICS) | 231 | Low | 231 LOC, no REDEFINES/ALTER (`app/cbl/COTRN01C.cbl:23`) |
| COMEN01C | online (CICS) | 213 | Low | 213 LOC, no REDEFINES/ALTER (`app/cbl/COMEN01C.cbl:23`) |
| PAUDBUNL | batch | 207 | High | IMS DL/I (`app/app-authorization-ims-db2-mq/cbl/PAUDBUNL.CBL:18`) |
| COPAUS2C | online (CICS) | 201 | Medium | 201 LOC, REDEFINES x1 (`app/app-authorization-ims-db2-mq/cbl/COPAUS2C.cbl:23`) |
| DBUNLDGS | batch | 198 | High | IMS DL/I (`app/app-authorization-ims-db2-mq/cbl/DBUNLDGS.CBL:18`) |
| COUSR01C | online (CICS) | 198 | Low | 198 LOC, no REDEFINES/ALTER (`app/cbl/COUSR01C.cbl:23`) |
| COADM01C | online (CICS) | 189 | Low | 189 LOC, no REDEFINES/ALTER (`app/cbl/COADM01C.cbl:23`) |
| COBTUPDT | batch | 177 | Low | 177 LOC, no REDEFINES/ALTER (`app/app-transaction-type-db2/cbl/COBTUPDT.cbl:23`) |
| COSGN00C | online (CICS) | 172 | Low | 172 LOC, no REDEFINES/ALTER (`app/cbl/COSGN00C.cbl:23`) |
| CBSTM03B | batch | 162 | Low | 162 LOC, no REDEFINES/ALTER (`app/cbl/CBSTM03B.CBL:2`) |
| CBACT03C | batch | 130 | Medium | 130 LOC, REDEFINES x1 (`app/cbl/CBACT03C.cbl:23`) |
| CBCUS01C | batch | 130 | Medium | 130 LOC, REDEFINES x1 (`app/cbl/CBCUS01C.cbl:23`) |
| CBACT02C | batch | 129 | Medium | 129 LOC, REDEFINES x1 (`app/cbl/CBACT02C.cbl:23`) |
| CSUTLDTC | batch | 114 | High | OCCURS DEPENDING ON x2 (`app/cbl/CSUTLDTC.cbl:20`) |
| COBDATFT | batch | 61 | Low | 61 LOC, no REDEFINES/ALTER (`app/asm/COBDATFT.asm:17`) |
| MVSWAIT | batch | 14 | Low | 14 LOC, no REDEFINES/ALTER (`app/asm/MVSWAIT.asm:17`) |
| COBSWAIT | batch | 13 | Low | 13 LOC, no REDEFINES/ALTER (`app/cbl/COBSWAIT.cbl:23`) |

## Open questions
- JES flavour, SORT product and security product (see Technology profile): operations, systems programmers, security administration.
- COCRDSEC / CDV1: was the program ever shipped? (`app/csd/CARDDEMO.CSD:388`). Owner: CardDemo maintainers.
- CBTRN01C: is it still used, and by which job? (`app/cbl/CBTRN01C.cbl:23`). Owner: batch operations.
- CA-7 jobs CLOSEFIL1/CLOSEFIL2 (9-character names) in `app/scheduler/CardDemo.ca7:216`: typo in the export or real jobs? Owner: scheduling.
- Compiler options (TRUNC, ARITH, NUMPROC) are not in the export; GnuCOBOL goldens assume `-std=ibm` defaults. Owner: build team.
- MQ queue definitions (MQSC) and trigger processes are absent; the request queue names come from trigger messages (`app/app-vsam-mq/cbl/COACCT01.cbl:197`). Owner: MQ administrators.
- Db2 BIND options for COTRTLIC/COTRTUPC/COBTUPDT (isolation, currency) are not in the export. Owner: DBA.

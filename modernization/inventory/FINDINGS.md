# Inventory findings: CardDemo (AWS CardDemo fork)

_Phase 1. Interprets `inventory.json` (schema `mainframe-inventory/v2`, produced by `tools/inventory.py --src app` from kit main `fe0320891f5d`) and adds judgment. Every table row cites at least one physical `file:line`. Where the tool's facts are wrong or incomplete, the correction and its evidence are stated in place._

## Summary
- Programs: 46 (batch 21, online 25). Code LOC: COBOL 22,904, PL/I 0, Assembler 75.
  - Of the 21 "batch": 2 are callable Assembler utilities (`COBDATFT`, `MVSWAIT`), 2 are callable COBOL subprograms (`CSUTLDTC`, called from online `app/cbl/CORPT00C.cbl:392` and `app/cbl/COTRN02C.cbl:393`, so it is really "both"; `CBSTM03B`, called from `app/cbl/CBSTM03A.CBL:351`), and 4 are IMS batch programs run through `DFSRRC00`.
- Entry points: CICS transactions 25 (24 with source; `CDV1` points at missing `COCRDSEC`), batch jobs 46 in 48 JCL members (plus 2 PROCs), scheduled jobs 30 rows across CA-7 and Control-M (16 distinct job names), MQ-triggered programs 3 (`COACCT01`, `CODATE01`, `COPAUA0C` take their input queue from the trigger message), TD queues 2 (`JOBS`, `CSSL`).
- Data stores: Db2 tables 3, VSAM KSDS clusters 10 (plus ESDS/RRDS/export variants defined in JCL), AIX/paths 3, GDG bases 10, IMS databases 4 DBDs (1 HIDAM, 1 index, 2 GSAM), MQ queues 3 literal names plus run-time names, sequential datasets about 20.
- Build options: none in the export (no `CBL`/`PROCESS` cards and no compile, link-edit or BIND JCL).

## Classified unknown members
_The tool leaves the ASCII seed files and one EBCDIC member unclassified; all ten are test data._

| File | Class | Evidence |
|---|---|---|
| `app/data/ASCII/acctdata.txt` | Seed data: account master, ASCII rendering with zoned-decimal overpunch (`{`) | `app/data/ASCII/acctdata.txt:1` (`00000000001Y00000001940{...2014-11-20`) |
| `app/data/ASCII/carddata.txt` | Seed data: card master (ASCII) | `app/data/ASCII/carddata.txt:1` |
| `app/data/ASCII/cardxref.txt` | Seed data: card/account cross-reference (ASCII) | `app/data/ASCII/cardxref.txt:1` |
| `app/data/ASCII/custdata.txt` | Seed data: customer master (ASCII) | `app/data/ASCII/custdata.txt:1` |
| `app/data/ASCII/dailytran.txt` | Seed data: daily transaction input for POSTTRAN (ASCII, 300 records) | `app/data/ASCII/dailytran.txt:1` |
| `app/data/ASCII/discgrp.txt` | Seed data: disclosure groups (interest rates) | `app/data/ASCII/discgrp.txt:1` |
| `app/data/ASCII/tcatbal.txt` | Seed data: transaction-category balances | `app/data/ASCII/tcatbal.txt:1` |
| `app/data/ASCII/trancatg.txt` | Seed data: transaction categories | `app/data/ASCII/trancatg.txt:1` |
| `app/data/ASCII/trantype.txt` | Seed data: transaction types | `app/data/ASCII/trantype.txt:1` |
| `app/data/EBCDIC/AWS.M2.CARDDEMO.DALYTRAN.PS.INIT` | Seed data: EBCDIC binary, a 350-byte initial daily-transaction file (one record), sibling of `AWS.M2.CARDDEMO.DALYTRAN.PS` | `app/data/EBCDIC/AWS.M2.CARDDEMO.DALYTRAN.PS.INIT:1` |

These ten matter for phase 5 only: they are candidate golden inputs, and the ASCII copies need the copybook layouts (`CVACT01Y`, `CVCUS01Y`, ...) to decode.

## Parse gaps
| File | What it is | Matters? | Evidence |
|---|---|---|---|
| `app/scheduler/CardDemo.ca7` | CA-7 `LJOB,LIST=ALL` report: per job a header, job-information flags, and a **TRIGGERED JOBS** list | **Yes.** The 270 uninterpreted lines include every trigger edge. `inventory.json` records 15 CA-7 jobs with empty `predecessors` and `triggers`, cites each job at the line where it is *triggered* rather than where it is defined, and omits jobs `CLOSEFIL1` and `CLOSEFIL2`. The chain was read by hand (see "Batch jobs and schedule") | `app/scheduler/CardDemo.ca7:18` (LJOB CLOSEFIL), `app/scheduler/CardDemo.ca7:42-43` (TRIGGERED JOBS: CBPAUP0J), `app/scheduler/CardDemo.ca7:216-217` (CLOSEFIL1, CLOSEFIL2) |

## Unresolved references
`inventory.json` reports no unresolved copybook or program references. The remaining items are run-time or vendor names, plus two dynamic targets the tool could not resolve.

| Reference | Type (missing / vendor / generated / dynamic) | Referenced from | Action / owner |
|---|---|---|---|
| `CDEMO-MENU-OPT-PGMNAME` | Dynamic XCTL target, resolvable: an 11-entry table of `VALUE` literals (COACTVWC ... COPAUS0C) in the menu copybook | `app/cbl/COMEN01C.cbl:185`; table `app/cpy/COMEN02Y.cpy:28-89`, field `app/cpy/COMEN02Y.cpy:97` | Phase 2: add edges COMEN01C to the 11 programs. The tool resolves `VALUE` on the data-name itself but not FILLER tables redefined as arrays |
| `CDEMO-ADMIN-OPT-PGMNAME` | Dynamic XCTL target, resolvable: 6-entry table (COUSR00C-03C, COTRTLIC, COTRTUPC) | `app/cbl/COADM01C.cbl:146`; table `app/cpy/COADM02Y.cpy:29-53`, field `app/cpy/COADM02Y.cpy:59` | Phase 2: add edges COADM01C to the 6 programs |
| `INPUT-QUEUE-NAME`, `WS-REQUEST-QNAME`, `WS-REPLY-QNAME` | Dynamic MQ queue names: input queue from the MQ trigger message (`MQTM-QNAME`), reply queue from the request's `MQMD-REPLYTOQ` | `app/app-vsam-mq/cbl/COACCT01.cbl:197`, `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:238`, `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:412-414` | MQ administrator: supply the MQSC (queues, PROCESS, INITQ) for these triggers; none is in the export |
| `N` (MQ "queue") | **False positive** from the tool: one-byte status flags whose names contain `QUEUE` with `VALUE 'N'` | `app/app-vsam-mq/cbl/COACCT01.cbl:16-22`, `app/app-vsam-mq/cbl/CODATE01.cbl:16-22` | None; recorded in the kit evaluation |
| `DFHAID`, `DFHBMSCA`, `CMQ*` copybooks; `CBLTDLI`, `CEE3ABD`, `CEEDAYS`, `MQOPEN/MQGET/MQPUT/MQPUT1/MQCLOSE` | Vendor (IBM CICS, MQ, IMS, Language Environment) | e.g. `app/app-vsam-mq/cbl/COACCT01.cbl:227` | Map to Java equivalents (JMS, `java.time`) in phase 6 |

## Programs referenced but missing
| Program | Referenced by | Likely cause | Action / owner |
|---|---|---|---|
| COCRDSEC | CICS transaction `CDV1` and `DEFINE PROGRAM` in group CARDDEMO | Stale CSD entry, or a program left out of the public CardDemo export | Application owner: confirm whether `CDV1` is live; if not, drop it from the CSD scope. `app/csd/CARDDEMO.CSD:211`, `app/csd/CARDDEMO.CSD:388-390` |

## Programs with no inbound reference
| Program | Evidence searched | Verdict |
|---|---|---|
| CBTRN01C | No JCL step, PROC, CALL, CSD entry, CA-7 or Control-M job references it (repository-wide search of `app/` finds it only in its own source). It reads DALYTRAN and the account, card, customer and xref masters, which looks like an earlier validation-only version of `POSTTRAN`/`CBTRN02C` | Probably dead; confirm with the owner before excluding. `app/cbl/CBTRN01C.cbl:23` |

All other "batch" programs are reached: the four IMS programs via `DFSRRC00 PARM=` (now reported by the tool), `CBSTM03B` and `CSUTLDTC` via CALL, `MVSWAIT` via `COBSWAIT`.

## Online entry points
CICS file names come from the CSD `DEFINE FILE` with DSNAME (`app/csd/CARDDEMO.CSD:1-89`). The main menu `CM00`/`COMEN01C` and admin menu `CA00`/`COADM01C` route by XCTL through the dynamic tables above. MQ-triggered programs are listed last.

| Transid | Program | Mapsets | Files / queues | Source |
|---|---|---|---|---|
| CC00 | COSGN00C (sign-on) | COSGN00 | USRSEC | `app/csd/CARDDEMO.CSD:378` |
| CM00 | COMEN01C (main menu) | COMEN01 | - (XCTL via COMEN02Y) | `app/csd/CARDDEMO.CSD:399` |
| CA00 | COADM01C (admin menu) | COADM01 | - (XCTL via COADM02Y) | `app/csd/CARDDEMO.CSD:327` |
| CAVW | COACTVWC | COACTVW | ACCTDAT, CUSTDAT, CXACAIX | `app/csd/CARDDEMO.CSD:317` |
| CAUP | COACTUPC | COACTUP | ACCTDAT, CUSTDAT, CXACAIX | `app/csd/CARDDEMO.CSD:306` |
| CCLI | COCRDLIC | COCRDLI | CARDDAT | `app/csd/CARDDEMO.CSD:357` |
| CCDL | COCRDSLC | COCRDSL | CARDDAT, CARDAIX | `app/csd/CARDDEMO.CSD:347` |
| CCUP | COCRDUPC | COCRDUP | CARDDAT | `app/csd/CARDDEMO.CSD:367` |
| CT00 | COTRN00C | COTRN00 | TRANSACT | `app/csd/CARDDEMO.CSD:419` |
| CT01 | COTRN01C | COTRN01 | TRANSACT | `app/csd/CARDDEMO.CSD:429` |
| CT02 | COTRN02C | COTRN02 | TRANSACT, CCXREF, CXACAIX | `app/csd/CARDDEMO.CSD:439` |
| CB00 | COBIL00C | COBIL00 | ACCTDAT, TRANSACT, CXACAIX | `app/csd/CARDDEMO.CSD:337` |
| CR00 | CORPT00C | CORPT00 | TD queue JOBS (submits report JCL) | `app/csd/CARDDEMO.CSD:409`, `app/csd/CARDDEMO.CSD:499` |
| CU00-CU03 | COUSR00C, COUSR01C, COUSR02C, COUSR03C | COUSR00-03 | USRSEC | `app/csd/CARDDEMO.CSD:449-479` |
| CDV1 | COCRDSEC (**missing**) | - | - | `app/csd/CARDDEMO.CSD:388` |
| CPVS | COPAUS0C (pending-authorization summary) | COPAU00 | ACCTDAT, CUSTDAT, CXACAIX; IMS DBPAUTP0 | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:49` |
| CPVD | COPAUS1C (authorization detail; LINKs COPAUS2C) | COPAU01 | IMS DBPAUTP0; Db2 AUTHFRDS via COPAUS2C | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:39` |
| CP00 | COPAUA0C (authorization request processor, MQ-triggered) | - | ACCTDAT, CCXREF, CUSTDAT; IMS DBPAUTP0; MQ request/reply; TD queue CSSL (CICS-supplied message log, so no CSD definition is expected) | `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:59`, `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:1002` |
| CTLI | COTRTLIC | COTRTLI | Db2 TRANSACTION_TYPE | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:25` |
| CTTU | COTRTUPC | COTRTUP | Db2 TRANSACTION_TYPE (and DCLGEN DCLTRCAT) | `app/app-transaction-type-db2/csd/CRDDEMOD.csd:35` |
| CDRA | COACCT01 (account inquiry over MQ) | - | ACCTDAT; MQ CARD.DEMO.REPLY.ACCT, CARD.DEMO.ERROR | `app/app-vsam-mq/csd/CRDDEMOM.csd:17` |
| CDRD | CODATE01 (date service over MQ) | - | MQ CARD.DEMO.REPLY.DATE, CARD.DEMO.ERROR | `app/app-vsam-mq/csd/CRDDEMOM.csd:27` |

## Batch jobs and schedule
Programs and utilities per job come from `jobs[].programs_run` and `jobs[].steps`. The "Runs after" column is the Control-M condition chain (`app/scheduler/CardDemo.controlm`). Jobs that only define, load or back up files (IDCAMS/IEBGENER) are setup and maintenance, not business batch.

| Job | Programs | Utilities / control cards | Runs after (Control-M; CA-7 below) | Source |
|---|---|---|---|---|
| CBPAUP0J | CBPAUP0C (via DFSRRC00 BMP, PSB PSBPAUTB) | DFSRRC00 | - | `app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:1` |
| DBPAUTP0 | DFSURGU0 (via DFSRRC00 ULU, PSB DBPAUTP0) | DFSRRC00, IEFBR14 | - | `app/app-authorization-ims-db2-mq/jcl/DBPAUTP0.jcl:1` |
| LOADPADB | PAUDBLOD (via DFSRRC00 BMP, PSB PSBPAUTB) | DFSRRC00 | - | `app/app-authorization-ims-db2-mq/jcl/LOADPADB.JCL:1` |
| UNLDGSAM | DBUNLDGS (via DFSRRC00 DLI, PSB DLIGSAMP) | DFSRRC00 | - | `app/app-authorization-ims-db2-mq/jcl/UNLDGSAM.JCL:1` |
| UNLDPADB | PAUDBUNL (via DFSRRC00 DLI, PSB PAUTBUNL) | DFSRRC00, IEFBR14 | - | `app/app-authorization-ims-db2-mq/jcl/UNLDPADB.JCL:1` |
| CREADB2 | DSNTEP4 (via DSN RUN PROGRAM), DSNTIAD (via DSN RUN PROGRAM) | IEFBR14, IKJEFT01 | - | `app/app-transaction-type-db2/jcl/CREADB21.jcl:1` |
| MNTTRDB2 | COBTUPDT (via DSN RUN PROGRAM) | IKJEFT01 | - | `app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:1` |
| TRANEXTR | DSNTIAUL (via DSN RUN PROGRAM) | IEBGENER, IEFBR14, IKJEFT01 | MNTTRDB2 | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:1` |
| ACCTFILE | - | IDCAMS | - | `app/jcl/ACCTFILE.jcl:1` |
| CARDFILE | - | IDCAMS, SDSF | - | `app/jcl/CARDFILE.jcl:1` |
| CBADMCDJ | - | DFHCSDUP | - | `app/jcl/CBADMCDJ.jcl:1` |
| CBEXPORT | CBEXPORT | IDCAMS | - | `app/jcl/CBEXPORT.jcl:1` |
| CBIMPORT | CBIMPORT | - | - | `app/jcl/CBIMPORT.jcl:1` |
| CLOSEFIL | - | SDSF | MNTTRDB2 | `app/jcl/CLOSEFIL.jcl:1` |
| COMBTRAN | - | IDCAMS, SORT | INTCALC | `app/jcl/COMBTRAN.jcl:1` |
| CREASTMT | CBSTM03A | IDCAMS, IEFBR14, SORT | - | `app/jcl/CREASTMT.JCL:1` |
| CUSTFILE | - | IDCAMS, SDSF | - | `app/jcl/CUSTFILE.jcl:1` |
| DALYREJS | - | IDCAMS | - | `app/jcl/DALYREJS.jcl:1` |
| DEFCUST | - | IDCAMS | - | `app/jcl/DEFCUST.jcl:1` |
| DEFGDGB | - | IDCAMS | - | `app/jcl/DEFGDGB.jcl:1` |
| DEFGDGD | - | IDCAMS, IEBGENER | - | `app/jcl/DEFGDGD.jcl:1` |
| DISCGRP | - | IDCAMS | CLOSEFIL | `app/jcl/DISCGRP.jcl:1` |
| DUSRSECJ | - | IDCAMS, IEBGENER, IEFBR14 | - | `app/jcl/DUSRSECJ.jcl:1` |
| ESDSRRDS | - | IDCAMS, IEBGENER, IEFBR14 | - | `app/jcl/ESDSRRDS.jcl:1` |
| FTPJCLS | - | FTP | - | `app/jcl/FTPJCL.JCL:1` |
| INTCALC | CBACT04C | - | CLOSEFIL | `app/jcl/INTCALC.jcl:1` |
| INTRDRJ1 | - | IDCAMS, IEBGENER | - | `app/jcl/INTRDRJ1.JCL:1` |
| INTRDRJ2 | - | IDCAMS | - | `app/jcl/INTRDRJ2.JCL:1` |
| OPENFIL | - | SDSF | WAITSTEP | `app/jcl/OPENFIL.jcl:1` |
| POSTTRAN | CBTRN02C | - | - | `app/jcl/POSTTRAN.jcl:1` |
| PRTCATBL | - | IEFBR14, PROC REPROC, SORT | - | `app/jcl/PRTCATBL.jcl:1` |
| READACCT | CBACT01C | IEFBR14 | - | `app/jcl/READACCT.jcl:1` |
| READCARD | CBACT02C | - | - | `app/jcl/READCARD.jcl:1` |
| READCUST | CBCUS01C | - | - | `app/jcl/READCUST.jcl:1` |
| READXREF | CBACT03C | - | - | `app/jcl/READXREF.jcl:1` |
| REPTFILE | - | IDCAMS | - | `app/jcl/REPTFILE.jcl:1` |
| TCATBALF | - | IDCAMS | - | `app/jcl/TCATBALF.jcl:1` |
| TRANBKP | - | IDCAMS, PROC REPROC | CLOSEFIL | `app/jcl/TRANBKP.jcl:1` |
| TRANCATG | - | IDCAMS | - | `app/jcl/TRANCATG.jcl:1` |
| TRANFILE | - | IDCAMS, SDSF | - | `app/jcl/TRANFILE.jcl:1` |
| TRANIDX | - | IDCAMS | - | `app/jcl/TRANIDX.jcl:1` |
| TRANREPT | CBTRN03C | PROC REPROC, SORT | - | `app/jcl/TRANREPT.jcl:1` |
| TRANTYPE | - | IDCAMS | - | `app/jcl/TRANTYPE.jcl:1` |
| TXT2PDF1 | - | IKJEFT1B | - | `app/jcl/TXT2PDF1.JCL:1` |
| WAITSTEP | COBSWAIT | - | COMBTRAN, DISCGRP, TRANBKP | `app/jcl/WAITSTEP.jcl:1` |
| XREFFILE | - | IDCAMS | - | `app/jcl/XREFFILE.jcl:1` |

**CA-7 chain, read by hand** (the tool did not capture it): CLOSEFIL triggers CBPAUP0J, then POSTTRAN, WAITSTEP, OPENFIL (SCHID 030, `app/scheduler/CardDemo.ca7:43-124`); CLOSEFIL, TRANTYPE, WAITSTEP, which then fans out to CLOSEFIL1 (SCHID 031: TRANCATG) and CLOSEFIL2 (SCHID 032: TCATBALF), both returning through WAITSTEP to CLOSEFIL (`app/scheduler/CardDemo.ca7:162-335`); CLOSEFIL, READACCT, READCARD, READCUST, READXREF, WAITSTEP, OPENFIL (`app/scheduler/CardDemo.ca7:340-453`); CLOSEFIL, CREASTMT, TXT2PDF1, WAITSTEP, OPENFIL (`app/scheduler/CardDemo.ca7:468-527`); OPENFIL, CLOSEFIL, PRTCATBL, WAITSTEP, OPENFIL (SCHID 031, `app/scheduler/CardDemo.ca7:532-569`). CLOSEFIL1 and CLOSEFIL2 are CA-7 job names with no JCL member of that name, presumably copies of `CLOSEFIL.jcl` under other job names.

COND logic that matters for parity: `CREASTMT` steps 020-040 are skipped on any prior non-zero RC (`app/jcl/CREASTMT.JCL:56`, `app/jcl/CREASTMT.JCL:79`); `TRANBKP` resets MAXCC up to 8 after DELETE (`app/jcl/TRANBKP.jcl:42`) and runs STEP10 with `COND=(4,LT)` (`app/jcl/TRANBKP.jcl:51`). `app/proc/TRANREPT.prc:1` declares itself `//REPROC PROC`, the same name as `app/proc/REPROC.prc:1`, so a JCLLIB search order decides which one `EXEC PROC=REPROC` gets.

## Data stores and users
| Store | Type | Definition | Programs (read/write) | Jobs |
|---|---|---|---|---|
| AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS (CICS ACCTDAT) | VSAM KSDS, key 11 at 0, LRECL 300 | `app/jcl/ACCTFILE.jcl:36`, `app/catlg/LISTCAT.txt:22`, `app/csd/CARDDEMO.CSD:1` | CBACT01C, CBACT04C, CBEXPORT, CBTRN02C; online COACCT01, COACTUPC (update), COACTVWC, COBIL00C (update), COPAUA0C, COPAUS0C | ACCTFILE (load), READACCT, INTCALC, POSTTRAN, CREASTMT, CBEXPORT |
| AWS.M2.CARDDEMO.CARDDATA.VSAM.KSDS (CARDDAT) + AIX/PATH (CARDAIX) | VSAM KSDS key 16 at 0, LRECL 150; AIX key 11 at **16** (account id) | `app/jcl/CARDFILE.jcl:50`, `app/jcl/CARDFILE.jcl:83`, `app/catlg/LISTCAT.txt:164`, `app/csd/CARDDEMO.CSD:13-25` | CBACT02C, CBEXPORT; online COCRDLIC, COCRDSLC, COCRDUPC (update) | CARDFILE, READCARD, CBEXPORT |
| AWS.M2.CARDDEMO.CARDXREF.VSAM.KSDS (CCXREF) + AIX/PATH (CXACAIX) | VSAM KSDS key 16, LRECL 50; AIX key 11 at 25 | `app/jcl/XREFFILE.jcl:39`, `app/jcl/XREFFILE.jcl:72`, `app/csd/CARDDEMO.CSD:37`, `app/csd/CARDDEMO.CSD:63` | CBACT03C, CBACT04C, CBEXPORT, CBTRN02C, CBTRN03C; online COPAUA0C, COTRN02C, and via CXACAIX COACTUPC, COACTVWC, COBIL00C, COPAUS0C | XREFFILE, READXREF, INTCALC, POSTTRAN, TRANREPT, CREASTMT, CBEXPORT |
| AWS.M2.CARDDEMO.CUSTDATA.VSAM.KSDS (CUSTDAT) | VSAM KSDS key 9, LRECL 500 | `app/jcl/CUSTFILE.jcl:46`, `app/csd/CARDDEMO.CSD:50` | CBCUS01C, CBEXPORT; online COACTUPC (update), COACTVWC, COPAUA0C, COPAUS0C | CUSTFILE, READCUST, CREASTMT, CBEXPORT |
| AWS.M2.CARDDEMO.TRANSACT.VSAM.KSDS (TRANSACT) + AIX | VSAM KSDS key 16, LRECL 350; AIX key 26 at 304 | `app/jcl/TRANFILE.jcl:49`, `app/jcl/TRANIDX.jcl:25`, `app/csd/CARDDEMO.CSD:76` | CBTRN02C (write), CBEXPORT; online COTRN00C, COTRN01C, COTRN02C (write), COBIL00C (write) | TRANFILE, TRANIDX, TRANBKP, COMBTRAN (reload), POSTTRAN, TRANREPT, CREASTMT, CBEXPORT |
| AWS.M2.CARDDEMO.USRSEC.VSAM.KSDS (USRSEC) | VSAM KSDS key 8, LRECL 80 | `app/jcl/DUSRSECJ.jcl:64`, `app/csd/CARDDEMO.CSD:88` | online COSGN00C (read), COUSR00C-03C (CRUD) | DUSRSECJ |
| AWS.M2.CARDDEMO.TCATBALF.VSAM.KSDS | VSAM KSDS key 17, LRECL 50 | `app/jcl/TCATBALF.jcl:36` | CBACT04C, CBTRN02C (update) | TCATBALF, INTCALC, POSTTRAN, PRTCATBL |
| AWS.M2.CARDDEMO.DISCGRP.VSAM.KSDS | VSAM KSDS key 16, LRECL 50 | `app/jcl/DISCGRP.jcl:36` | CBACT04C (read) | DISCGRP, INTCALC |
| AWS.M2.CARDDEMO.TRANTYPE / TRANCATG VSAM.KSDS | VSAM KSDS keys 2 and 6, LRECL 60 | `app/jcl/TRANTYPE.jcl:36`, `app/jcl/TRANCATG.jcl:36` | CBTRN03C (read) | TRANTYPE, TRANCATG, TRANREPT |
| AWS.M2.CARDDEMO.USRSEC.VSAM.ESDS / .RRDS, AWS.CUSTDATA.CLUSTER, AWS.M2.CARDDEMO.EXPORT.DATA, AWS.M2.CARDDEMO.TRXFL.VSAM.KSDS | Demo/auxiliary VSAM (ESDS/RRDS demos, export file, statement work file) | `app/jcl/ESDSRRDS.jcl:65`, `app/jcl/DEFCUST.jcl:35`, `app/jcl/CBEXPORT.jcl:30`, `app/jcl/CREASTMT.JCL:29` | CBEXPORT/CBIMPORT (EXPORT.DATA), CBSTM03A/CBSTM03B (TRXFL) | ESDSRRDS, DEFCUST, CBEXPORT, CBIMPORT, CREASTMT |
| GDG bases DALYREJS, SYSTRAN, TRANSACT.BKUP/.DALY/.COMBINED, TRANREPT, TCATBALF.BKUP, TRANTYPE.BKUP, TRANCATG.PS.BKUP, DISCGRP.BKUP | GDG, limit 5 (REPTFILE redefines TRANREPT with limit 10) | `app/jcl/DEFGDGB.jcl:24-54`, `app/jcl/DEFGDGD.jcl:27-73`, `app/jcl/DALYREJS.jcl:24`, `app/jcl/REPTFILE.jcl:25` | CBTRN02C (DALYREJS +1), CBACT04C (SYSTRAN +1), CBTRN03C (TRANREPT) | DEFGDGB, DEFGDGD, POSTTRAN, INTCALC, COMBTRAN, TRANREPT, TRANBKP |
| AWS.M2.CARDDEMO.DALYTRAN.PS and other sequential (STATEMNT.PS/HTML, *.IMPORT, ACCTDATA.ARRYPS/VBPS/PSCOMP, DATEPARM, PAUTDB.*.FILEO) | Sequential | `app/jcl/POSTTRAN.jcl:30`, `app/jcl/CREASTMT.JCL:79`, `app/jcl/READACCT.jcl:32` | CBTRN02C, CBSTM03A, CBIMPORT, CBACT01C, CBTRN03C, PAUDBLOD, PAUDBUNL | POSTTRAN, CREASTMT, TXT2PDF1, CBIMPORT, READACCT, TRANREPT, LOADPADB, UNLDPADB |
| TRANSACTION_TYPE | Db2 table, PK TR_TYPE | `app/app-transaction-type-db2/ddl/TRNTYPE.ddl:1`, DCLGEN `app/app-transaction-type-db2/dcl/DCLTRTYP.dcl:28` | COTRTLIC (cursor read, update, delete), COTRTUPC (insert/update/delete), COBTUPDT (batch maintenance) | CREADB2, MNTTRDB2, TRANEXTR (DSNTIAUL unload) |
| TRANSACTION_TYPE_CATEGORY | Db2 table, PK TRC_TYPE_CODE + TRC_TYPE_CATEGORY | `app/app-transaction-type-db2/ddl/TRNTYCAT.ddl:1` | No program SQL; COTRTUPC only includes DCLGEN `DCLTRCAT` (`app/app-transaction-type-db2/cbl/COTRTUPC.cbl:288`) | CREADB2, TRANEXTR |
| AUTHFRDS | Db2 table, PK CARD_NUM + AUTH_TS | `app/app-authorization-ims-db2-mq/ddl/AUTHFRDS.ddl:1` | COPAUS2C (INSERT, UPDATE) | - |
| DBPAUTP0 (+ index DBPAUTX0) | IMS HIDAM: PAUTSUM0 root, PAUTDTL1 child | `app/app-authorization-ims-db2-mq/ims/DBPAUTP0.dbd:18`, `app/app-authorization-ims-db2-mq/ims/DBPAUTX0.dbd:18` | COPAUA0C, COPAUS0C, COPAUS1C (CICS DL/I); CBPAUP0C, PAUDBLOD (BMP, PSB PSBPAUTB); PAUDBUNL (PSB PAUTBUNL); DBUNLDGS (PSB DLIGSAMP) | CBPAUP0J, LOADPADB, UNLDPADB, UNLDGSAM, DBPAUTP0 (DFSURGU0 unload) |
| PASFLDBD, PADFLDBD | IMS GSAM | `app/app-authorization-ims-db2-mq/ims/PASFLDBD.DBD:22`, `app/app-authorization-ims-db2-mq/ims/DLIGSAMP.PSB:18` | DBUNLDGS | UNLDGSAM |
| CARD.DEMO.REPLY.ACCT, CARD.DEMO.REPLY.DATE, CARD.DEMO.ERROR | MQ queues (literal names; no MQSC in export) | `app/app-vsam-mq/cbl/COACCT01.cbl:261`, `app/app-vsam-mq/cbl/CODATE01.cbl:210`, `app/app-vsam-mq/cbl/COACCT01.cbl:296` | COACCT01, CODATE01 (put) | - |
| JOBS | CICS TD queue (extrapartition to the internal reader) | `app/csd/CARDDEMO.CSD:499` | CORPT00C (write) | submits report JCL |

## Shared copybooks
| Copybook | Programs | Files / datasets it describes | Source |
|---|---|---|---|
| COCOM01Y | 21 online programs | CICS COMMAREA (`CARDDEMO-COMMAREA`) passed on every XCTL; the main inter-program contract | `app/cpy/COCOM01Y.cpy:19` |
| CVACT01Y | 14 | Account record, ACCTDATA KSDS and ACCTDATA.IMPORT | `app/cpy/CVACT01Y.cpy:4` |
| CVACT03Y | 14 | Card cross-reference record, CARDXREF KSDS | `app/cpy/CVACT03Y.cpy:4` |
| CVTRA05Y | 11 | Transaction record, TRANSACT KSDS | `app/cpy/CVTRA05Y.cpy:4` |
| CVACT02Y | 10 | Card record, CARDDATA KSDS | `app/cpy/CVACT02Y.cpy:4` |
| CVCUS01Y | 10 | Customer record, CUSTDATA KSDS | `app/cpy/CVCUS01Y.cpy:4` |
| CSUSR01Y | 14 | User security record, USRSEC KSDS | `app/cpy/CSUSR01Y.cpy:17` |
| COTTL01Y, CSDAT01Y, CSMSG01Y | 21 each | Screen titles, date fields, messages (not files) | `app/cpy/COTTL01Y.cpy:17`, `app/cpy/CSDAT01Y.cpy:17`, `app/cpy/CSMSG01Y.cpy:17` |
| CIPAUSMY, CIPAUDTY | 7 and 8 | IMS segments PAUTSUM0 and PAUTDTL1 of DBPAUTP0 | `app/app-authorization-ims-db2-mq/cpy/CIPAUSMY.cpy:1`, `app/app-authorization-ims-db2-mq/cpy/CIPAUDTY.cpy:1` |
| PAUTBPCB, IMSFUNCS | 3 each | IMS PCB mask and DL/I function codes | `app/app-authorization-ims-db2-mq/cpy/PAUTBPCB.CPY:17`, `app/app-authorization-ims-db2-mq/cpy/IMSFUNCS.cpy:17` |
| DCLTRTYP | 3 | DCLGEN for Db2 TRANSACTION_TYPE | `app/app-transaction-type-db2/dcl/DCLTRTYP.dcl:28` |
| CVEXPORT | 2 (CBEXPORT, CBIMPORT) | Export/import record, EXPORT.DATA | `app/cpy/CVEXPORT.cpy:9` |
| CVTRA01Y, CVTRA06Y | 2 each | Transaction-category balance and daily-transaction records | `app/cpy/CVTRA01Y.cpy:4`, `app/cpy/CVTRA06Y.cpy:4` |
| COMEN02Y, COADM02Y | 1 each | Menu option tables that are the targets of the dynamic XCTLs | `app/cpy/COMEN02Y.cpy:19`, `app/cpy/COADM02Y.cpy:19` |

## Build and runtime options
No compiler, link-edit, BIND or LE runtime options are in the export: `build_options` is empty and a search for `CBL`/`PROCESS` cards and compile PARMs under `app/` finds nothing. TRUNC, ARITH, NUMPROC and DYNAM settings are therefore unknown. The table stays empty until the owners supply the compile/link/bind procedures (see open questions).

| Option set | Applies to | Behaviour impact | Source |
|---|---|---|---|

## Programs by complexity
Rule from the `mainframe-inventory` skill: Low < 500 LOC and no REDEFINES/ALTER; High > 2,000 LOC, heavy REDEFINES (10 or more here), ALTER, or IMS; else Medium. The new `commarea_odo` flag on every online program is the standard CICS commarea idiom `OCCURS 1 TO 32767 TIMES DEPENDING ON EIBCALEN` (e.g. `app/cbl/COACTUPC.cbl:856`), so it is not used as a complexity driver. Counts: High 10, Medium 20, Low 16.

| Program | Runtime | LOC | Complexity | Why |
|---|---|---|---|---|
| COACTUPC | online | 3368 | High | 3368 LOC, REDEFINES x43, GO TO x51, COMP-3 x4; `app/cbl/COACTUPC.cbl:22` |
| COTRTLIC | online | 1597 | High | REDEFINES x12, GO TO x28, COMP-3 x8, Db2 SQL; `app/app-transaction-type-db2/cbl/COTRTLIC.cbl:25` |
| COTRTUPC | online | 1241 | Medium | REDEFINES x2, GO TO x23, COMP-3 x1, Db2 SQL; `app/app-transaction-type-db2/cbl/COTRTUPC.cbl:22` |
| COCRDUPC | online | 1194 | Medium | REDEFINES x8, GO TO x21; `app/cbl/COCRDUPC.cbl:23` |
| COCRDLIC | online | 1093 | Medium | REDEFINES x6, GO TO x16, COMP-3 x1; `app/cbl/COCRDLIC.cbl:26` |
| COPAUS0C | online | 792 | High | REDEFINES x2, IMS DL/I x6; `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:23` |
| CBSTM03A | batch | 784 | High | REDEFINES x1, ALTER x4, GO TO x14, COMP-3 x1; `app/cbl/CBSTM03A.CBL:2` |
| COPAUA0C | online | 771 | High | REDEFINES x2, COMP-3 x3, IMS DL/I x8, MQ; `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl:23` |
| COACTVWC | online | 703 | Medium | REDEFINES x2, GO TO x9; `app/cbl/COACTVWC.cbl:22` |
| COCRDSLC | online | 642 | Medium | REDEFINES x6, GO TO x9; `app/cbl/COCRDSLC.cbl:23` |
| CBTRN02C | batch | 619 | Medium | REDEFINES x2; `app/cbl/CBTRN02C.cbl:23` |
| COTRN02C | online | 614 | Medium | -; `app/cbl/COTRN02C.cbl:23` |
| CBACT04C | batch | 552 | Medium | REDEFINES x2; `app/cbl/CBACT04C.cbl:23` |
| CBTRN03C | batch | 545 | Medium | REDEFINES x1, COMP-3 x2; `app/cbl/CBTRN03C.cbl:23` |
| COUSR00C | online | 531 | Medium | -; `app/cbl/COUSR00C.cbl:23` |
| COTRN00C | online | 529 | Medium | -; `app/cbl/COTRN00C.cbl:23` |
| COACCT01 | online | 500 | Medium | REDEFINES x2, COMP-3 x1, MQ; `app/app-vsam-mq/cbl/COACCT01.cbl:2` |
| CORPT00C | online | 498 | Medium | REDEFINES x1, GO TO x1; `app/cbl/CORPT00C.cbl:24` |
| COPAUS1C | online | 461 | High | REDEFINES x1, IMS DL/I x7; `app/app-authorization-ims-db2-mq/cbl/COPAUS1C.cbl:23` |
| COBIL00C | online | 420 | Low | COMP-3 x1; `app/cbl/COBIL00C.cbl:24` |
| CBTRN01C | batch | 415 | Medium | REDEFINES x1; `app/cbl/CBTRN01C.cbl:23` |
| CODATE01 | online | 409 | Low | COMP-3 x1, MQ; `app/app-vsam-mq/cbl/CODATE01.cbl:2` |
| CBEXPORT | batch | 396 | Low | <500 LOC, no REDEFINES/ALTER; `app/cbl/CBEXPORT.cbl:2` |
| CBACT01C | batch | 358 | Medium | REDEFINES x2, COMP-3 x2; `app/cbl/CBACT01C.cbl:23` |
| CBIMPORT | batch | 337 | Low | <500 LOC, no REDEFINES/ALTER; `app/cbl/CBIMPORT.cbl:2` |
| COUSR02C | online | 303 | Low | <500 LOC, no REDEFINES/ALTER; `app/cbl/COUSR02C.cbl:23` |
| CBPAUP0C | batch IMS BMP | 266 | High | IMS DL/I x5; `app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl:23` |
| PAUDBLOD | batch IMS BMP | 251 | High | COMP-3 x2, IMS DL/I x3; `app/app-authorization-ims-db2-mq/cbl/PAUDBLOD.CBL:18` |
| COUSR03C | online | 251 | Low | <500 LOC, no REDEFINES/ALTER; `app/cbl/COUSR03C.cbl:23` |
| COTRN01C | online | 231 | Low | <500 LOC, no REDEFINES/ALTER; `app/cbl/COTRN01C.cbl:23` |
| COMEN01C | online | 213 | Low | <500 LOC, no REDEFINES/ALTER; `app/cbl/COMEN01C.cbl:23` |
| PAUDBUNL | batch IMS DLI | 207 | High | COMP-3 x1, IMS DL/I x2; `app/app-authorization-ims-db2-mq/cbl/PAUDBUNL.CBL:18` |
| COPAUS2C | online | 201 | Medium | REDEFINES x1, COMP-3 x1, Db2 SQL; `app/app-authorization-ims-db2-mq/cbl/COPAUS2C.cbl:23` |
| DBUNLDGS | batch IMS DLI | 198 | High | COMP-3 x1, IMS DL/I x4; `app/app-authorization-ims-db2-mq/cbl/DBUNLDGS.CBL:18` |
| COUSR01C | online | 198 | Low | <500 LOC, no REDEFINES/ALTER; `app/cbl/COUSR01C.cbl:23` |
| COADM01C | online | 189 | Low | <500 LOC, no REDEFINES/ALTER; `app/cbl/COADM01C.cbl:23` |
| COBTUPDT | batch | 177 | Low | Db2 SQL; `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:23` |
| COSGN00C | online | 172 | Low | <500 LOC, no REDEFINES/ALTER; `app/cbl/COSGN00C.cbl:23` |
| CBSTM03B | batch (subprogram of CBSTM03A) | 162 | Low | GO TO x13; `app/cbl/CBSTM03B.CBL:2` |
| CBACT03C | batch | 130 | Medium | REDEFINES x1; `app/cbl/CBACT03C.cbl:23` |
| CBCUS01C | batch | 130 | Medium | REDEFINES x1; `app/cbl/CBCUS01C.cbl:23` |
| CBACT02C | batch | 129 | Medium | REDEFINES x1; `app/cbl/CBACT02C.cbl:23` |
| CSUTLDTC | both (called from online CORPT00C/COTRN02C) | 114 | Medium | REDEFINES x3, OCCURS DEPENDING ON x2; `app/cbl/CSUTLDTC.cbl:20` |
| COBDATFT | callable ASM utility | 61 | Low | <500 LOC, no REDEFINES/ALTER; `app/asm/COBDATFT.asm:17` |
| MVSWAIT | callable ASM utility (called by COBSWAIT) | 14 | Low | <500 LOC, no REDEFINES/ALTER; `app/asm/MVSWAIT.asm:17` |
| COBSWAIT | batch | 13 | Low | <500 LOC, no REDEFINES/ALTER; `app/cbl/COBSWAIT.cbl:23` |

## Open questions
1. Is transaction `CDV1` / program `COCRDSEC` live? It is in the CSD but not in the export.
2. Is `CBTRN01C` dead code? Nothing references it.
3. Are the three optional modules (authorization IMS/Db2/MQ, transaction-type Db2, VSAM-MQ) in scope for the first waves, or later?
4. Which schedule is authoritative, CA-7 or Control-M? They disagree: Control-M chains MNTTRDB2 before CLOSEFIL and INTCALC before COMBTRAN; CA-7 has neither MNTTRDB2 nor INTCALC.
5. Who owns MQ definitions? Supply the MQSC for the trigger queues, PROCESS definitions and initiation queues behind COACCT01, CODATE01 and COPAUA0C.
6. Please supply the compile, link-edit and Db2 BIND procedures (or a list of options), so arithmetic-affecting options (TRUNC, ARITH, NUMPROC) are known before parity testing.
7. Which `REPROC` PROC does production use, given that `app/proc/TRANREPT.prc` also declares that name?

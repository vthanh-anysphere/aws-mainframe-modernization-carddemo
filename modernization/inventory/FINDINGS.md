# Inventory findings: CardDemo (AWS CardDemo fork)

_Phase 1. Interprets `inventory.json` (facts, produced by `tools/inventory.py --src app`) and adds judgment. Every claim cites file:line. Where the tool's facts were wrong or incomplete, the correction is stated with its evidence._

## Summary
- Programs: 46 (batch 21, online 25) per `inventory.json`. Code LOC: COBOL 22,904, PL/I 0, Assembler 75.
  - Of the 21 "batch": 2 are callable Assembler utilities (`COBDATFT`, `MVSWAIT`), 2 are callable COBOL subprograms (`CSUTLDTC` called from `app/cbl/CORPT00C.cbl:392` and `app/cbl/COTRN02C.cbl:393`; `CBSTM03B` called from `app/cbl/CBSTM03A.CBL:351`), and 4 are IMS batch (BMP/DLI) programs.
  - Online count is right, but the tool's `cics_commands` facts miss commands whose verb is on the line after `EXEC CICS` (207 captured vs 240 `EXEC CICS` occurrences; e.g. `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl:322`).
- Data stores: Db2 tables 3 (2 referenced by program SQL), VSAM files 10 (8 KSDS + 2 AIX paths; 16 IDCAMS `DEFINE CLUSTER` statements in JCL), IMS databases 1 HIDAM + 1 index + 2 GSAM, sequential datasets ~20 DD names (below), MQ queues (names resolved at run time), 1 CICS TD queue.
- CICS: 25 transactions across 4 CSD files (`app/csd/CARDDEMO.CSD:306-480`, `app/app-authorization-ims-db2-mq/csd/CRDDEMO2.csd:39-60`, `app/app-transaction-type-db2/csd/CRDDEMOD.csd:25-36`, `app/app-vsam-mq/csd/CRDDEMOM.csd:17-28`); 21 BMS mapsets. The tool classifies CSD and BMS members but does not parse them; the transaction→program map here was read by hand.

## Classified unknown members
| File | Class | Evidence |
|---|---|---|
| `app/app-authorization-ims-db2-mq/README.md`, `app/app-transaction-type-db2/README.md`, `app/app-vsam-mq/README.md` | Documentation (module READMEs) | Line 1 of each, e.g. `app/app-vsam-mq/README.md:1` "Account Extractions using MQ and VSAM" |
| `app/catlg/LISTCAT.txt` | VSAM/ICF catalog listing (IDCAMS `LISTCAT LEVEL(AWS.M2.CARDDEMO) ALL`) — key source for phase 4 keys/AIX | `app/catlg/LISTCAT.txt:1-4` |
| `app/data/ASCII/*.txt` (9 files: acctdata, carddata, cardxref, custdata, dailytran, discgrp, tcatbal, trancatg, trantype) | Seed data, ASCII rendering of the EBCDIC `.PS` files (zoned decimals with overpunch, e.g. `{`) | `app/data/ASCII/acctdata.txt:1` |
| `app/data/EBCDIC/AWS.M2.CARDDEMO.DALYTRAN.PS.INIT` | Seed data (EBCDIC, binary) — initial daily-transaction file | `file` reports binary data; sibling of `AWS.M2.CARDDEMO.DALYTRAN.PS` |
| `app/data/EBCDIC/.gitkeep` | Placeholder, ignore | empty file |
| `app/scheduler/CardDemo.ca7` | CA-7 job schedule listing (job definitions, e.g. `CLOSEFIL`) | `app/scheduler/CardDemo.ca7:18-27` |
| `app/scheduler/CardDemo.controlm` | Control-M XML job definitions (15 `<JOB>` entries, folder `DAILY-TransactionBackup`) | `app/scheduler/CardDemo.controlm:1-3` |

## Unresolved references
| Reference | Type (missing / vendor / dynamic) | Referenced from | Action / owner |
|---|---|---|---|
| `BINLBL` | **False positive** (tool reported "missing from export") — a storage label, matched by the regex on the word `LOAD` in an Assembler remark | `app/asm/MVSWAIT.asm:22` (`ST 1,BINLBL  LOAD BINLBL WITH DELAY VALUE`) | None; kit bug recorded in the evaluation |
| `COCRDSEC` | **Missing from export** (not reported by the tool, which does not parse CSD) | `app/csd/CARDDEMO.CSD:388-390` (`DEFINE TRANSACTION(CDV1) ... PROGRAM(COCRDSEC)`) | Ask the application owner whether CDV1/COCRDSEC is live or a stale CSD entry |
| `CDEMO-TO-PROGRAM` (19 sites) | Dynamic XCTL target | e.g. `app/cbl/COMEN01C.cbl:97-199`; menu targets in `app/cpy/COMEN02Y.cpy:97` (`CDEMO-MENU-OPT-PGMNAME`) | Resolve from menu copybooks + CSD in phase 2 |
| `CCARD-NEXT-PROG`, `LIT-ADDTPGM`, `LIT-MENUPGM` | Dynamic XCTL targets (literal data-names) | see `inventory.json` `dynamic_references` | Resolve from `VALUE` clauses in phase 2 |
| `WS-PGM-AUTH-FRAUD` | Dynamic LINK, resolves to `COPAUS2C` | `app/app-authorization-ims-db2-mq/cbl/COPAUS1C.cbl:35`, `:248-249` | Edge COPAUS1C → COPAUS2C for phase 2 |
| `DFHAID`, `DFHBMSCA`, `CMQ*` copybooks; `CBLTDLI`, `CEE3ABD`, `CEEDAYS`, `MQOPEN/MQGET/MQPUT/MQPUT1/MQCLOSE` | Vendor (IBM CICS, MQ, IMS, LE) | `inventory.json` `system_references` | Map to Java equivalents (Spring/JMS, LE date → `java.time`) in phase 6 |
| `AUTHFRDS` (DCLGEN include) | Resolved member, but **dependency missed by the tool**: `EXEC SQL` and `INCLUDE AUTHFRDS` are on separate lines | `app/app-authorization-ims-db2-mq/cbl/COPAUS2C.cbl:65-69` | Add edge COPAUS2C → AUTHFRDS.dcl in phase 2 |

## Programs by complexity
Rule from the `mainframe-inventory` skill: Low < 500 LOC and no REDEFINES/ALTER; High > 2,000 LOC, heavy REDEFINES (≥ 10 here), ALTER, or IMS; else Medium.
The tool's `occurs_depending=1` on every online program is the CICS commarea idiom `OCCURS 1 TO 32767 TIMES DEPENDING ON EIBCALEN` (e.g. `app/cbl/COSGN00C.cbl:67`), so it is **not** used as a complexity driver. Counts: High 10, Medium 20, Low 16.

| Program | Runtime | LOC | Complexity | Why | Source |
|---|---|---|---|---|---|
| COACTUPC | online | 3368 | High | 3368 LOC, REDEFINES x43, GO TO x51, COMP-3 x4 | `app/cbl/COACTUPC.cbl` |
| COTRTLIC | online | 1597 | High | REDEFINES x12, GO TO x28, COMP-3 x8, Db2 SQL | `app/app-transaction-type-db2/cbl/COTRTLIC.cbl` |
| COTRTUPC | online | 1241 | Medium | 1241 LOC, REDEFINES x2, GO TO x23, COMP-3 x1, Db2 SQL | `app/app-transaction-type-db2/cbl/COTRTUPC.cbl` |
| COCRDUPC | online | 1194 | Medium | 1194 LOC, REDEFINES x8, GO TO x21 | `app/cbl/COCRDUPC.cbl` |
| COCRDLIC | online | 1093 | Medium | 1093 LOC, REDEFINES x6, GO TO x16, COMP-3 x1 | `app/cbl/COCRDLIC.cbl` |
| COPAUS0C | online | 792 | High | IMS DL/I | `app/app-authorization-ims-db2-mq/cbl/COPAUS0C.cbl` |
| CBSTM03A | batch | 784 | High | ALTER x4, GO TO x14, COMP-3 x1 | `app/cbl/CBSTM03A.CBL` |
| COPAUA0C | online | 771 | High | IMS DL/I, COMP-3 x3, MQ | `app/app-authorization-ims-db2-mq/cbl/COPAUA0C.cbl` |
| COACTVWC | online | 703 | Medium | 703 LOC, REDEFINES x2, GO TO x9 | `app/cbl/COACTVWC.cbl` |
| COCRDSLC | online | 642 | Medium | 642 LOC, REDEFINES x6, GO TO x9 | `app/cbl/COCRDSLC.cbl` |
| CBTRN02C | batch | 619 | Medium | 619 LOC, REDEFINES x2 | `app/cbl/CBTRN02C.cbl` |
| COTRN02C | online | 614 | Medium | 614 LOC | `app/cbl/COTRN02C.cbl` |
| CBACT04C | batch | 552 | Medium | 552 LOC, REDEFINES x2 | `app/cbl/CBACT04C.cbl` |
| CBTRN03C | batch | 545 | Medium | 545 LOC, REDEFINES x1, COMP-3 x2 | `app/cbl/CBTRN03C.cbl` |
| COUSR00C | online | 531 | Medium | 531 LOC | `app/cbl/COUSR00C.cbl` |
| COTRN00C | online | 529 | Medium | 529 LOC | `app/cbl/COTRN00C.cbl` |
| COACCT01 | online | 500 | Medium | 500 LOC, REDEFINES x2, COMP-3 x1, MQ | `app/app-vsam-mq/cbl/COACCT01.cbl` |
| CORPT00C | online | 498 | Medium | REDEFINES x1, GO TO x1 | `app/cbl/CORPT00C.cbl` |
| COPAUS1C | online | 461 | High | IMS DL/I | `app/app-authorization-ims-db2-mq/cbl/COPAUS1C.cbl` |
| COBIL00C | online | 420 | Low | <500 LOC, no REDEFINES/ALTER, COMP-3 x1 | `app/cbl/COBIL00C.cbl` |
| CBTRN01C | batch | 415 | Medium | REDEFINES x1 | `app/cbl/CBTRN01C.cbl` |
| CODATE01 | online | 409 | Low | <500 LOC, no REDEFINES/ALTER, COMP-3 x1, MQ | `app/app-vsam-mq/cbl/CODATE01.cbl` |
| CBEXPORT | batch | 396 | Low | <500 LOC, no REDEFINES/ALTER | `app/cbl/CBEXPORT.cbl` |
| CBACT01C | batch | 358 | Medium | REDEFINES x2, COMP-3 x2 | `app/cbl/CBACT01C.cbl` |
| CBIMPORT | batch | 337 | Low | <500 LOC, no REDEFINES/ALTER | `app/cbl/CBIMPORT.cbl` |
| COUSR02C | online | 303 | Low | <500 LOC, no REDEFINES/ALTER | `app/cbl/COUSR02C.cbl` |
| CBPAUP0C | batch (IMS BMP/DLI) | 266 | High | IMS DL/I | `app/app-authorization-ims-db2-mq/cbl/CBPAUP0C.cbl` |
| PAUDBLOD | batch (IMS BMP/DLI) | 251 | High | IMS DL/I, COMP-3 x2 | `app/app-authorization-ims-db2-mq/cbl/PAUDBLOD.CBL` |
| COUSR03C | online | 251 | Low | <500 LOC, no REDEFINES/ALTER | `app/cbl/COUSR03C.cbl` |
| COTRN01C | online | 231 | Low | <500 LOC, no REDEFINES/ALTER | `app/cbl/COTRN01C.cbl` |
| COMEN01C | online | 213 | Low | <500 LOC, no REDEFINES/ALTER | `app/cbl/COMEN01C.cbl` |
| PAUDBUNL | batch (IMS BMP/DLI) | 207 | High | IMS DL/I, COMP-3 x1 | `app/app-authorization-ims-db2-mq/cbl/PAUDBUNL.CBL` |
| COPAUS2C | online | 201 | Medium | REDEFINES x1, COMP-3 x1, Db2 SQL | `app/app-authorization-ims-db2-mq/cbl/COPAUS2C.cbl` |
| DBUNLDGS | batch (IMS BMP/DLI) | 198 | High | IMS DL/I, COMP-3 x1 | `app/app-authorization-ims-db2-mq/cbl/DBUNLDGS.CBL` |
| COUSR01C | online | 198 | Low | <500 LOC, no REDEFINES/ALTER | `app/cbl/COUSR01C.cbl` |
| COADM01C | online | 189 | Low | <500 LOC, no REDEFINES/ALTER | `app/cbl/COADM01C.cbl` |
| COBTUPDT | batch | 177 | Low | <500 LOC, no REDEFINES/ALTER, Db2 SQL | `app/app-transaction-type-db2/cbl/COBTUPDT.cbl` |
| COSGN00C | online | 172 | Low | <500 LOC, no REDEFINES/ALTER | `app/cbl/COSGN00C.cbl` |
| CBSTM03B | batch | 162 | Low | <500 LOC, no REDEFINES/ALTER, GO TO x13 | `app/cbl/CBSTM03B.CBL` |
| CBACT03C | batch | 130 | Medium | REDEFINES x1 | `app/cbl/CBACT03C.cbl` |
| CBCUS01C | batch | 130 | Medium | REDEFINES x1 | `app/cbl/CBCUS01C.cbl` |
| CBACT02C | batch | 129 | Medium | REDEFINES x1 | `app/cbl/CBACT02C.cbl` |
| CSUTLDTC | batch | 114 | Medium | REDEFINES x3 | `app/cbl/CSUTLDTC.cbl` |
| COBDATFT | batch (callable ASM utility) | 61 | Low | <500 LOC, no REDEFINES/ALTER | `app/asm/COBDATFT.asm` |
| MVSWAIT | batch (callable ASM utility) | 14 | Low | <500 LOC, no REDEFINES/ALTER | `app/asm/MVSWAIT.asm` |
| COBSWAIT | batch | 13 | Low | <500 LOC, no REDEFINES/ALTER | `app/cbl/COBSWAIT.cbl` |

Batch orphans (no JCL step, no caller): `CBTRN01C` (`app/cbl/CBTRN01C.cbl`, no reference anywhere else under `app/`). The four IMS batch programs also look orphaned in `inventory.json`, but they run through the IMS region controller: `CBPAUP0C` (`app/app-authorization-ims-db2-mq/jcl/CBPAUP0J.jcl:24-25`), `PAUDBLOD` (`jcl/LOADPADB.JCL:26-27`), `PAUDBUNL` (`jcl/UNLDPADB.JCL:38-39`), `DBUNLDGS` (`jcl/UNLDGSAM.JCL:26-27`), all `EXEC PGM=DFSRRC00,PARM='BMP|DLI,<program>,<psb>'`.

## Data stores and users
CICS file names are resolved from the programs' `VALUE` literals (e.g. `app/cbl/COACTUPC.cbl:573-582`, `app/cbl/COSGN00C.cbl:39`) to CSD `DEFINE FILE` entries; the tool records only the data-name. Read/write direction is not in `inventory.json` and is left for phase 4.

| Store | Type | Programs (read/write) |
|---|---|---|
| ACCTDAT | VSAM KSDS `AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS` (`app/csd/CARDDEMO.CSD:1-2`; batch DD `ACCTFILE` → same DSN at `app/jcl/POSTTRAN.jcl:39-40`) | CBACT01C (batch DD ACCTFILE), CBACT04C (batch DD ACCTFILE), CBEXPORT (batch DD ACCTFILE), CBSTM03B (batch DD ACCTFILE), CBTRN01C (batch DD ACCTFILE), CBTRN02C (batch DD ACCTFILE), COACCT01 (CICS), COACTUPC (CICS), COACTVWC (CICS), COBIL00C (CICS), COPAUA0C (CICS), COPAUS0C (CICS) |
| ACCTOUT | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBIMPORT (batch DD ACCTOUT) |
| ARRYFILE | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBACT01C (batch DD ARRYFILE) |
| CARDAIX | VSAM AIX path over CARDDATA (`app/csd/CARDDEMO.CSD:13-14`) | COCRDSLC (CICS) |
| CARDDAT | VSAM KSDS `AWS.M2.CARDDEMO.CARDDATA.VSAM.KSDS` (`app/csd/CARDDEMO.CSD:25-26`) | CBACT02C (batch DD CARDFILE), CBEXPORT (batch DD CARDFILE), CBTRN01C (batch DD CARDFILE), COCRDLIC (CICS), COCRDSLC (CICS), COCRDUPC (CICS) |
| CARDOUT | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBIMPORT (batch DD CARDOUT) |
| CCXREF | VSAM KSDS `AWS.M2.CARDDEMO.CARDXREF.VSAM.KSDS` (`app/csd/CARDDEMO.CSD:37-39`; DD `XREFFILE` at `app/jcl/POSTTRAN.jcl:32-33`) | CBACT03C (batch DD XREFFILE), CBACT04C (batch DD XREFFILE), CBEXPORT (batch DD XREFFILE), CBSTM03B (batch DD XREFFILE), CBTRN01C (batch DD XREFFILE), CBTRN02C (batch DD XREFFILE), CBTRN03C (batch DD CARDXREF), COPAUA0C (CICS), COTRN02C (CICS) |
| CUSTDAT | VSAM KSDS `AWS.M2.CARDDEMO.CUSTDATA.VSAM.KSDS` (`app/csd/CARDDEMO.CSD:50-52`) | CBCUS01C (batch DD CUSTFILE), CBEXPORT (batch DD CUSTFILE), CBSTM03B (batch DD CUSTFILE), CBTRN01C (batch DD CUSTFILE), COACTUPC (CICS), COACTVWC (CICS), COPAUA0C (CICS), COPAUS0C (CICS) |
| CUSTOUT | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBIMPORT (batch DD CUSTOUT) |
| CXACAIX | VSAM AIX path over CARDXREF (`app/csd/CARDDEMO.CSD:63-65`) | COACTUPC (CICS), COACTVWC (CICS), COBIL00C (CICS), COPAUS0C (CICS), COTRN02C (CICS) |
| DALYREJS | Sequential GDG `AWS.M2.CARDDEMO.DALYREJS(+1)`, LRECL 430 (`app/jcl/POSTTRAN.jcl:34-38`) | CBTRN02C (batch DD DALYREJS) |
| DALYTRAN | Sequential `AWS.M2.CARDDEMO.DALYTRAN.PS` (`app/jcl/POSTTRAN.jcl:30-31`) | CBTRN01C (batch DD DALYTRAN), CBTRN02C (batch DD DALYTRAN) |
| DATEPARM | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBTRN03C (batch DD DATEPARM) |
| DISCGRP | VSAM KSDS `AWS.M2.CARDDEMO.DISCGRP.VSAM.KSDS` (`app/jcl/INTCALC.jcl:35-36`) | CBACT04C (batch DD DISCGRP) |
| ERROUT | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBIMPORT (batch DD ERROUT) |
| EXPFILE | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBEXPORT (batch DD EXPFILE), CBIMPORT (batch DD EXPFILE) |
| HTMLFILE | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBSTM03A (batch DD HTMLFILE) |
| INFILE1 | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | PAUDBLOD (batch DD INFILE1) |
| INFILE2 | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | PAUDBLOD (batch DD INFILE2) |
| INPFILE | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | COBTUPDT (batch DD INPFILE) |
| OUTFIL1 | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | PAUDBUNL (batch DD OUTFIL1) |
| OUTFIL2 | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | PAUDBUNL (batch DD OUTFIL2) |
| OUTFILE | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBACT01C (batch DD OUTFILE) |
| STMTFILE | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBSTM03A (batch DD STMTFILE) |
| TCATBALF | VSAM KSDS `AWS.M2.CARDDEMO.TCATBALF.VSAM.KSDS` (`app/jcl/POSTTRAN.jcl:41-42`) | CBACT04C (batch DD TCATBALF), CBTRN02C (batch DD TCATBALF) |
| TRANCATG | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBTRN03C (batch DD TRANCATG) |
| TRANREPT | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBTRN03C (batch DD TRANREPT) |
| TRANSACT | VSAM KSDS `AWS.M2.CARDDEMO.TRANSACT.VSAM.KSDS` (`app/csd/CARDDEMO.CSD:76-77`; DD `TRANFILE` at `app/jcl/POSTTRAN.jcl:28-29`). Caveat: CBACT04C's `TRANSACT` DD is a new GDG output `AWS.M2.CARDDEMO.SYSTRAN(+1)` in `app/jcl/INTCALC.jcl:37-41`, not the KSDS | CBACT04C (batch DD TRANSACT), CBEXPORT (batch DD TRANSACT), CBSTM03B (batch DD TRNXFILE), CBTRN01C (batch DD TRANFILE), CBTRN02C (batch DD TRANFILE), CBTRN03C (batch DD TRANFILE), COBIL00C (CICS), COTRN00C (CICS), COTRN01C (CICS), COTRN02C (CICS) |
| TRANTYPE | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBTRN03C (batch DD TRANTYPE) |
| TRNXOUT | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBIMPORT (batch DD TRNXOUT) |
| USRSEC | VSAM KSDS `AWS.M2.CARDDEMO.USRSEC.VSAM.KSDS` (`app/csd/CARDDEMO.CSD:88-89`) | COSGN00C (CICS), COUSR00C (CICS), COUSR01C (CICS), COUSR02C (CICS), COUSR03C (CICS) |
| VBRCFILE | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBACT01C (batch DD VBRCFILE) |
| XREFOUT | Sequential/other DD (DSN not yet resolved; inventory does not link DD→DSN) | CBIMPORT (batch DD XREFOUT) |
| TRANSACTION_TYPE | Db2 table `CARDDEMO.TRANSACTION_TYPE` (`app/app-transaction-type-db2/ddl/TRNTYPE.ddl`) | COTRTLIC, COTRTUPC (CICS); COBTUPDT (batch, `app/app-transaction-type-db2/cbl/COBTUPDT.cbl:138-202`) |
| TRANSACTION_TYPE_CATEGORY | Db2 table (`app/app-transaction-type-db2/ddl/TRNTYCAT.ddl`; DCLGEN `dcl/DCLTRCAT.dcl:28`) | No program SQL references it; COTRTUPC copies DCLGEN `DCLTRCAT` only |
| AUTHFRDS | Db2 table `CARDDEMO.AUTHFRDS` (`app/app-authorization-ims-db2-mq/ddl/AUTHFRDS.ddl`) | COPAUS2C (CICS, INSERT/UPDATE at `cbl/COPAUS2C.cbl:142`, `:223`) |
| DBPAUTP0 | IMS HIDAM DB, segments PAUTSUM0 → PAUTDTL1 (`app/app-authorization-ims-db2-mq/ims/DBPAUTP0.dbd:18-36`), index DBPAUTX0 | COPAUA0C, COPAUS0C, COPAUS1C (CICS EXEC DLI); CBPAUP0C, PAUDBLOD (BMP via PSBPAUTB); PAUDBUNL, DBUNLDGS (DLI) |
| PASFLDBD / PADFLDBD | IMS GSAM (`ims/PASFLDBD.DBD:22`, `ims/PADFLDBD.DBD:22`) | DBUNLDGS via PSB DLIGSAMP (`ims/DLIGSAMP.PSB:18-23`, `jcl/UNLDGSAM.JCL:26-27`) |
| MQ queues | IBM MQ (queue names supplied at run time, e.g. `INPUT-QUEUE-NAME` at `app/app-vsam-mq/cbl/COACCT01.cbl:94-96`) | COACCT01, CODATE01, COPAUA0C |
| JOBS | CICS TD queue (`app/csd/CARDDEMO.CSD:499`) | CORPT00C writes job JCL (`app/cbl/CORPT00C.cbl:517`) |

## Open questions
1. Is transaction `CDV1` / program `COCRDSEC` live? It is in the CSD but not in the export (`app/csd/CARDDEMO.CSD:388-390`).
2. Is `CBTRN01C` dead code? No JCL or caller references it.
3. Are the three optional modules (authorization IMS/Db2/MQ, transaction-type Db2, VSAM-MQ) in scope for the first waves, or later?
4. Which CA-7 / Control-M schedule is authoritative for batch ordering (`app/scheduler/`)?
5. Who owns MQ queue definitions? Queue names are supplied at run time, not in source.

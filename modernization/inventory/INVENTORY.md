# Inventory report

Source root: `app`

| Metric | Value |
|---|---|
| Programs | 46 (21 batch, 25 online) |
| Code LOC by language | cobol: 22904, assembler: 75 |
| JCL jobs/procs | 48 |
| Embedded SQL tables | 2 |
| Programs using IMS DL/I | 7 |
| Programs using MQ | 3 |
| Unresolved references (missing from export) | 1 |
| Dynamic call/XCTL targets (resolved at run time) | 5 |
| IBM system/middleware references | 16 |

## Members by kind

| Kind | Count |
|---|---|
| assembler | 2 |
| assembler_macro | 2 |
| bms | 21 |
| cics_csd | 5 |
| cobol | 44 |
| control | 8 |
| copybook | 63 |
| data | 13 |
| db2_dclgen | 3 |
| db2_ddl | 6 |
| ims_dbd | 4 |
| ims_psb | 4 |
| jcl | 46 |
| jcl_proc | 2 |
| unknown | 17 |

## Programs (largest first)

| Program | Lang | Runtime | LOC | Copybooks | Calls | CICS LINK/XCTL | SQL tables | Flags |
|---|---|---|---|---|---|---|---|---|
| COACTUPC | cobol | online | 3368 | 56 | 0 | 1 | 0 | comp3=4, redefines=43, occurs_depending=1, goto=51 |
| COTRTLIC | cobol | online | 1597 | 14 | 0 | 2 | 1 | comp3=8, redefines=12, occurs_depending=1, goto=28 |
| COTRTUPC | cobol | online | 1241 | 15 | 0 | 1 | 1 | comp3=1, redefines=2, occurs_depending=1, goto=23 |
| COCRDUPC | cobol | online | 1194 | 13 | 0 | 1 | 0 | redefines=8, occurs_depending=1, goto=21 |
| COCRDLIC | cobol | online | 1093 | 11 | 0 | 2 | 0 | comp3=1, redefines=6, occurs_depending=1, goto=16 |
| COPAUS0C | cobol | online | 792 | 14 | 0 | 1 | 0 | redefines=2, occurs_depending=1 |
| CBSTM03A | cobol | batch | 784 | 4 | 2 | 0 | 0 | comp3=1, redefines=1, alter=4, goto=14 |
| COPAUA0C | cobol | online | 771 | 16 | 4 | 0 | 0 | comp3=3, redefines=2 |
| COACTVWC | cobol | online | 703 | 15 | 0 | 1 | 0 | redefines=2, occurs_depending=1, goto=9 |
| COCRDSLC | cobol | online | 642 | 13 | 0 | 1 | 0 | redefines=6, occurs_depending=1, goto=9 |
| CBTRN02C | cobol | batch | 619 | 5 | 1 | 0 | 0 | redefines=2 |
| COTRN02C | cobol | online | 614 | 10 | 1 | 1 | 0 | occurs_depending=1 |
| CBACT04C | cobol | batch | 552 | 5 | 1 | 0 | 0 | redefines=2 |
| CBTRN03C | cobol | batch | 545 | 5 | 1 | 0 | 0 | comp3=2, redefines=1 |
| COUSR00C | cobol | online | 531 | 8 | 0 | 1 | 0 | occurs_depending=1 |
| COTRN00C | cobol | online | 529 | 8 | 0 | 1 | 0 | occurs_depending=1 |
| COACCT01 | cobol | online | 500 | 7 | 4 | 0 | 0 | comp3=1, redefines=2 |
| CORPT00C | cobol | online | 498 | 8 | 1 | 1 | 0 | redefines=1, occurs_depending=1, goto=1 |
| COPAUS1C | cobol | online | 461 | 10 | 0 | 2 | 0 | redefines=1, occurs_depending=1 |
| COBIL00C | cobol | online | 420 | 10 | 0 | 1 | 0 | comp3=1, occurs_depending=1 |
| CBTRN01C | cobol | batch | 415 | 6 | 1 | 0 | 0 | redefines=1 |
| CODATE01 | cobol | online | 409 | 6 | 4 | 0 | 0 | comp3=1 |
| CBEXPORT | cobol | batch | 396 | 6 | 1 | 0 | 0 |  |
| CBACT01C | cobol | batch | 358 | 2 | 2 | 0 | 0 | comp3=2, redefines=2 |
| CBIMPORT | cobol | batch | 337 | 6 | 1 | 0 | 0 |  |
| COUSR02C | cobol | online | 303 | 8 | 0 | 1 | 0 | occurs_depending=1 |
| CBPAUP0C | cobol | batch | 266 | 2 | 0 | 0 | 0 |  |
| PAUDBLOD | cobol | batch | 251 | 4 | 1 | 0 | 0 | comp3=2 |
| COUSR03C | cobol | online | 251 | 8 | 0 | 1 | 0 | occurs_depending=1 |
| COTRN01C | cobol | online | 231 | 8 | 0 | 1 | 0 | occurs_depending=1 |
| COMEN01C | cobol | online | 213 | 9 | 0 | 1 | 0 | occurs_depending=1 |
| PAUDBUNL | cobol | batch | 207 | 4 | 1 | 0 | 0 | comp3=1 |
| COPAUS2C | cobol | online | 201 | 1 | 0 | 0 | 1 | redefines=1, comp3=1 |
| DBUNLDGS | cobol | batch | 198 | 6 | 1 | 0 | 0 | comp3=1 |
| COUSR01C | cobol | online | 198 | 8 | 0 | 1 | 0 | occurs_depending=1 |
| COADM01C | cobol | online | 189 | 9 | 0 | 1 | 0 | occurs_depending=1 |
| COBTUPDT | cobol | batch | 177 | 1 | 0 | 0 | 1 |  |
| COSGN00C | cobol | online | 172 | 8 | 0 | 2 | 0 | occurs_depending=1 |
| CBSTM03B | cobol | batch | 162 | 0 | 0 | 0 | 0 | goto=13 |
| CBACT03C | cobol | batch | 130 | 1 | 1 | 0 | 0 | redefines=1 |
| CBCUS01C | cobol | batch | 130 | 1 | 1 | 0 | 0 | redefines=1 |
| CBACT02C | cobol | batch | 129 | 1 | 1 | 0 | 0 | redefines=1 |
| CSUTLDTC | cobol | batch | 114 | 0 | 1 | 0 | 0 | redefines=3 |
| COBDATFT | assembler | batch | 61 | 1 | 0 | 0 | 0 |  |
| MVSWAIT | assembler | batch | 14 | 0 | 1 | 0 | 0 |  |
| COBSWAIT | cobol | batch | 13 | 0 | 1 | 0 | 0 |  |

## Unresolved references (ask the owning team for these members)

- `program:BINLBL` (1 refs)

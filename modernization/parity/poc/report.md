# Parity report

**Functional parity: 44.44%** (8/18 cases, 10 not measured) - threshold 95.0% - BELOW THRESHOLD

Measured parity: 100.0% (8/8 measured cases). Not-measured cases count as not passing in functional parity.

Record parity (informational): 100.0% (139/139 records)

Program coverage: 1 of 5 programs exercised by a measured case, 1 by a passing case; not measured: COACCT01, CODATE01, COTRTLIC, COTRTUPC

Rule coverage: 11 of 126 approved rules exercised by a measured case, 11 by a passing case; not exercised: BR-COACCT01-001, BR-COACCT01-002, BR-COACCT01-003, BR-COACCT01-004, BR-COACCT01-005, BR-COACCT01-006, BR-COACCT01-007, BR-COACCT01-008, BR-COACCT01-009, BR-COACCT01-010, BR-COACCT01-011, BR-COACCT01-012, BR-COACCT01-013, BR-COACCT01-014, BR-COACCT01-015, BR-COBTUPDT-007, BR-CODATE01-001, BR-CODATE01-002, BR-CODATE01-003, BR-CODATE01-004, BR-CODATE01-005, BR-CODATE01-006, BR-CODATE01-007, BR-CODATE01-008, BR-CODATE01-009, BR-CODATE01-010, BR-CODATE01-011, BR-COTRTLIC-001, BR-COTRTLIC-002, BR-COTRTLIC-003, BR-COTRTLIC-004, BR-COTRTLIC-005, BR-COTRTLIC-006, BR-COTRTLIC-007, BR-COTRTLIC-008, BR-COTRTLIC-009, BR-COTRTLIC-010, BR-COTRTLIC-011, BR-COTRTLIC-012, BR-COTRTLIC-013, BR-COTRTLIC-014, BR-COTRTLIC-015, BR-COTRTLIC-016, BR-COTRTLIC-017, BR-COTRTLIC-018, BR-COTRTLIC-019, BR-COTRTLIC-020, BR-COTRTLIC-021, BR-COTRTLIC-022, BR-COTRTLIC-023, BR-COTRTLIC-024, BR-COTRTLIC-025, BR-COTRTLIC-026, BR-COTRTLIC-027, BR-COTRTLIC-028, BR-COTRTLIC-029, BR-COTRTLIC-030, BR-COTRTLIC-031, BR-COTRTLIC-032, BR-COTRTLIC-033, BR-COTRTLIC-034, BR-COTRTLIC-035, BR-COTRTLIC-036, BR-COTRTLIC-037, BR-COTRTLIC-038, BR-COTRTLIC-039, BR-COTRTLIC-040, BR-COTRTLIC-041, BR-COTRTLIC-042, BR-COTRTLIC-043, BR-COTRTUPC-001, BR-COTRTUPC-002, BR-COTRTUPC-003, BR-COTRTUPC-004, BR-COTRTUPC-005, BR-COTRTUPC-006, BR-COTRTUPC-007, BR-COTRTUPC-008, BR-COTRTUPC-009, BR-COTRTUPC-010, BR-COTRTUPC-011, BR-COTRTUPC-012, BR-COTRTUPC-013, BR-COTRTUPC-014, BR-COTRTUPC-015, BR-COTRTUPC-016, BR-COTRTUPC-017, BR-COTRTUPC-018, BR-COTRTUPC-019, BR-COTRTUPC-020, BR-COTRTUPC-021, BR-COTRTUPC-022, BR-COTRTUPC-023, BR-COTRTUPC-024, BR-COTRTUPC-025, BR-COTRTUPC-026, BR-COTRTUPC-027, BR-COTRTUPC-028, BR-COTRTUPC-029, BR-COTRTUPC-030, BR-COTRTUPC-031, BR-COTRTUPC-032, BR-COTRTUPC-033, BR-COTRTUPC-034, BR-COTRTUPC-035, BR-COTRTUPC-036, BR-COTRTUPC-037, BR-COTRTUPC-038, BR-COTRTUPC-039, BR-COTRTUPC-040, BR-COTRTUPC-041, BR-COTRTUPC-042, BR-COTRTUPC-043, BR-COTRTUPC-044, BR-COTRTUPC-045

| Case | Result | Files |
|---|---|---|
| poc-coacct01-inquiry | NOT MEASURED | Needs a CICS region and an IBM MQ queue manager (MQOPEN/MQGET/MQPUT, trigger message); neither is available, and the MQ copybooks are not in the export. |
| poc-cobtupdt-add | PASS | RETURN-CODE.txt: identical (1/1), SYSTSPRT.txt: identical (10/10), TRANSACTION_TYPE.dat: identical (10/10) |
| poc-cobtupdt-comment-invalid | PASS | RETURN-CODE.txt: identical (1/1), SYSTSPRT.txt: identical (9/9), TRANSACTION_TYPE.dat: identical (7/7) |
| poc-cobtupdt-delete | PASS | RETURN-CODE.txt: identical (1/1), SYSTSPRT.txt: identical (7/7), TRANSACTION_TYPE.dat: identical (7/7) |
| poc-cobtupdt-delete-missing | NOT MEASURED | Golden would come from the Open-COBOL-ESQL/PostgreSQL emulator, which differs from Db2 here: a DELETE that matches no row returns SQLCODE 0, Db2 returns +100. |
| poc-cobtupdt-delete-referenced | NOT MEASURED | Golden would come from the Open-COBOL-ESQL/PostgreSQL emulator, which differs from Db2 here: a delete blocked by TRANSACTION_TYPE_CATEGORY rows returns SQLCODE -400, Db2 returns -532. |
| poc-cobtupdt-duplicate-add | NOT MEASURED | Golden would come from the Open-COBOL-ESQL/PostgreSQL emulator, which differs from Db2 here: a duplicate key returns SQLCODE -403, Db2 returns -803, and the message text carries the code. |
| poc-cobtupdt-empty | PASS | RETURN-CODE.txt: identical (1/1), SYSTSPRT.txt: identical (1/1), TRANSACTION_TYPE.dat: identical (7/7) |
| poc-cobtupdt-error-then-sql | PASS | RETURN-CODE.txt: identical (1/1), SYSTSPRT.txt: identical (6/6), TRANSACTION_TYPE.dat: identical (8/8) |
| poc-cobtupdt-message-remnant | NOT MEASURED | Golden would come from the Open-COBOL-ESQL/PostgreSQL emulator, which differs from Db2 here: the long message needs a negative SQLCODE (Db2 -803, emulator -403), so the remnant text differs. |
| poc-cobtupdt-mixed | PASS | RETURN-CODE.txt: identical (1/1), SYSTSPRT.txt: identical (18/18), TRANSACTION_TYPE.dat: identical (8/8) |
| poc-cobtupdt-open-failure | NOT MEASURED | INPFILE missing: on GnuCOBOL the program loops forever after 'OPEN FILE NOT OK' (status 35, READ never reaches AT END); on z/OS the unhandled READ error abends. Neither is a capturable golden. |
| poc-cobtupdt-unvalidated-code | PASS | RETURN-CODE.txt: identical (1/1), SYSTSPRT.txt: identical (10/10), TRANSACTION_TYPE.dat: identical (9/9) |
| poc-cobtupdt-update | PASS | RETURN-CODE.txt: identical (1/1), SYSTSPRT.txt: identical (7/7), TRANSACTION_TYPE.dat: identical (7/7) |
| poc-cobtupdt-update-missing | NOT MEASURED | Golden would come from the Open-COBOL-ESQL/PostgreSQL emulator, which differs from Db2 here: an UPDATE that matches no row returns SQLCODE 0, Db2 returns +100 ('No records found.'). |
| poc-codate01-date | NOT MEASURED | Needs a CICS region and an IBM MQ queue manager (MQOPEN/MQGET/MQPUT, trigger message); neither is available, and the MQ copybooks are not in the export. |
| poc-cotrtlic-list-page | NOT MEASURED | Needs a CICS region (BMS map I/O, COMMAREA, SYNCPOINT) and Db2; no CICS runtime is available off-mainframe here. |
| poc-cotrtupc-update | NOT MEASURED | Needs a CICS region (BMS map I/O, COMMAREA, SYNCPOINT) and Db2; no CICS runtime is available off-mainframe here. |

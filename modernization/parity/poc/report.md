# Parity report

**Functional parity: 43.75%** (7/16 cases, 9 not measured) - threshold 95.0% - BELOW THRESHOLD

Measured parity: 100.0% (7/7 measured cases). Not-measured cases count as not passing in functional parity.

Record parity (informational): 100.0% (117/117 records)

Program coverage: 1 of 5 programs exercised by a measured case, 1 by a passing case; not measured: COACCT01, CODATE01, COTRTLIC, COTRTUPC

Rule coverage: 5 of 31 approved rules exercised by a measured case, 5 by a passing case; not exercised: BR-COACCT01-004, BR-COACCT01-006, BR-COACCT01-012, BR-COACCT01-017, BR-COBTUPDT-007, BR-COBTUPDT-008, BR-CODATE01-008, BR-CODATE01-013, BR-COTRTLIC-014, BR-COTRTLIC-017, BR-COTRTLIC-021, BR-COTRTLIC-022, BR-COTRTLIC-024, BR-COTRTLIC-027, BR-COTRTLIC-035, BR-COTRTLIC-037, BR-COTRTLIC-038, BR-COTRTUPC-007, BR-COTRTUPC-014, BR-COTRTUPC-016, BR-COTRTUPC-019, BR-COTRTUPC-021, BR-COTRTUPC-024, BR-COTRTUPC-025, BR-COTRTUPC-033, BR-COTRTUPC-034

| Case | Result | Files |
|---|---|---|
| poc-add-new-types | PASS | RETURN_CODE.txt: identical (1/1), SYSOUT.txt: identical (7/7), TRANSACTION_TYPE.txt: identical (9/9) |
| poc-add-then-delete | PASS | RETURN_CODE.txt: identical (1/1), SYSOUT.txt: identical (7/7), TRANSACTION_TYPE.txt: identical (7/7) |
| poc-cdra-account-inquiry | NOT MEASURED | Not measured: COACCT01 needs a CICS runtime and IBM MQ, which this environment does not have, and no online recordings exist in the export. Its rules are proved by unit tests only. |
| poc-cdrd-date-request | NOT MEASURED | Not measured: CODATE01 needs a CICS runtime and IBM MQ, which this environment does not have, and no online recordings exist in the export. Its rules are proved by unit tests only. |
| poc-comment-lines | PASS | RETURN_CODE.txt: identical (1/1), SYSOUT.txt: identical (8/8), TRANSACTION_TYPE.txt: identical (8/8) |
| poc-ctli-list-first-page | NOT MEASURED | Not measured: COTRTLIC needs a CICS runtime and Db2, which this environment does not have, and no online recordings exist in the export. Its rules are proved by unit tests only. |
| poc-cttu-add-type | NOT MEASURED | Not measured: COTRTUPC needs a CICS runtime and Db2, which this environment does not have, and no online recordings exist in the export. Its rules are proved by unit tests only. |
| poc-delete-missing | NOT MEASURED | Not measured: Open-COBOL-ESQL returns SQLCODE 0, not +100, for a DELETE that removes no row (same evidence). Needs a Db2 run. |
| poc-delete-referenced | NOT MEASURED | Not measured: deleting a type that categories refer to gives SQLCODE -400 under Open-COBOL-ESQL where Db2 gives -532 (evidence file, section 3). Needs a Db2 run. |
| poc-duplicate-add | NOT MEASURED | Not measured: PostgreSQL via Open-COBOL-ESQL reports SQLCODE -403 where Db2 reports -803, so the logged message differs (evidence file, section 2). Needs a Db2 run. |
| poc-error-then-continue | NOT MEASURED | Not measured: after any SQL error PostgreSQL aborts the whole transaction, so later valid records fail (-400) and earlier ones are rolled back, while Db2 fails only the one statement and commits the rest (evidence file, section 2). This case also exercises the leftover-message tail (BR-COBTUPDT-009). Needs a Db2 run. |
| poc-invalid-action-last | PASS | RETURN_CODE.txt: identical (1/1), SYSOUT.txt: identical (6/6), TRANSACTION_TYPE.txt: identical (8/8) |
| poc-invalid-action-lowercase | PASS | RETURN_CODE.txt: identical (1/1), SYSOUT.txt: identical (3/3), TRANSACTION_TYPE.txt: identical (7/7) |
| poc-mixed-batch | PASS | RETURN_CODE.txt: identical (1/1), SYSOUT.txt: identical (18/18), TRANSACTION_TYPE.txt: identical (8/8) |
| poc-update-existing | PASS | RETURN_CODE.txt: identical (1/1), SYSOUT.txt: identical (7/7), TRANSACTION_TYPE.txt: identical (7/7) |
| poc-update-missing | NOT MEASURED | Not measured: Open-COBOL-ESQL (e116b6a) returns SQLCODE 0, not +100, for an UPDATE that changes no row, so the legacy run prints 'RECORD UPDATED SUCCESSFULLY' where Db2 prints 'No records found.' and sets RC 4 (evidence: modernization/parity/poc/evidence/ocesql-vs-db2.txt). Needs a Db2 run. |

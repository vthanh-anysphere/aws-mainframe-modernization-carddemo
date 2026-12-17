# Parity exceptions: scope poc

Functional parity is 43.75% (7 of 16 cases) against a 95% threshold. Measured parity is 100% (7 of 7). All 9 non-passing cases are **not measured**: no legacy run could produce a trustworthy golden in this environment. None is a known divergence of the migrated code. The gate stays failed until these cases are measured; no normalisation was added.

Owner for every entry: Avery Quinn (to assign a mainframe test window), pending confirmation by the repo owner.

| Case | Root cause | What closes it |
|---|---|---|
| poc-update-missing | Open-COBOL-ESQL returns SQLCODE 0, not +100, for an UPDATE that changes no row (`evidence/ocesql-vs-db2.txt`, section 1) | Run MNTTRDB2 on Db2 for z/OS with this input and capture SYSOUT, the table and the return code |
| poc-delete-missing | Same as above, for DELETE | Db2 run |
| poc-duplicate-add | PostgreSQL through Open-COBOL-ESQL reports -403 where Db2 reports -803 (section 2) | Db2 run |
| poc-delete-referenced | Foreign-key failure is -400 under Open-COBOL-ESQL, -532 on Db2 (section 3) | Db2 run |
| poc-error-then-continue | PostgreSQL aborts the whole transaction after any error; Db2 fails one statement (section 2). Also exercises BR-COBTUPDT-009 | Db2 run |
| poc-ctli-list-first-page | COTRTLIC needs CICS and Db2; no CICS region here and no recordings in the export | A recorded CICS session (screen in and out per step) from the legacy region |
| poc-cttu-add-type | COTRTUPC, same as above | Recorded CICS session |
| poc-cdra-account-inquiry | COACCT01 needs CICS and IBM MQ, and the CMQ* copybooks are not in the export | A captured request and reply pair, with the error queue, from the legacy queue manager |
| poc-cdrd-date-request | CODATE01, same as above | Captured request and reply pair |

Until then the 4 online programs are covered by unit tests only (110 tests), written from the rule catalog, which a person has not reviewed for the rules that still have open questions.

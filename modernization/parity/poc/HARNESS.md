# Parity harness: scope `poc`

_Phase 5 (revised during phase 7). Cases, how goldens are produced, rule coverage and known gaps. Run `bin/run-legacy.sh poc` to reproduce every golden on this page._

## Summary
- **Golden cases produced: 9. Cases not measured: 11.**
  - All 9 goldens come from running the **unmodified legacy COBTUPDT** (job MNTTRDB2). It is precompiled with Open-COBOL-ESQL 1.4.0, compiled with GnuCOBOL 3.1.2 `-std=ibm`, and run against PostgreSQL 16.16. That database is built from the legacy DDL and seed files, both run unmodified. Build details and hashes are in `evidence/mnttrdb2-build.txt`.
  - COTRTLIC, COTRTUPC (CICS + Db2), COACCT01 and CODATE01 (CICS + IBM MQ) cannot run off-mainframe, so they have **no measured case**.
- First revision (phase 5): no goldens at all, because a plain `cobc` cannot compile EXEC SQL. Phase 7 found that a free precompiler runs COBTUPDT's three static SQL statements unchanged, so the harness was revised and phase 5 re-gated.
- Normalisations: **none** (`modernization/parity/parity.config.json` is empty).

## How goldens are produced (recipe `mnttrdb2-ocesql`)
- Run `bin/run-legacy.sh poc`. The sources are copied to a temporary directory and the legacy tree is never written. The script checks that the copy of `COBTUPDT.cbl` is byte-identical to the legacy file.
- `bin/legacy/DSNRUN.cbl` stands in for `IKJEFT01` / `DSN SYSTEM(DAZ1)` / `RUN PROGRAM(COBTUPDT)`: it connects to the database and then CALLs COBTUPDT.
- **Harness adaptation (flag for morning review):** the DCLGEN `DCLTRTYP` is used with its `EXEC SQL DECLARE ... TABLE` block commented out. ocesql cannot parse it, and in Db2 it only drives precompile-time checks. The host-variable layout is unchanged. This is not an output normalisation.
- Database: for each case, a fresh `carddemo_legacy` database. The script runs `CREATE SCHEMA carddemo`, then `ddl/TRNTYPE.ddl` and the case's seed file (`ctl/DB2LTTYP.ctl`) unmodified. A one-row `SYSIBM.SYSDUMMY1` lets the Db2 seed SQL run as written.
- Input: `golden/<case>/inputs/INPFILE`, fixed 53-byte records (RECORDING MODE F, no line ends). It is written from the case's `records` in `cases.json`.
- Outputs: `SYSTSPRT.txt` holds the program's DISPLAY lines, as GnuCOBOL writes them (newline-terminated, trailing blanks kept). `RETURN-CODE.txt` holds the step's return code. The TSO `READY`/`DSN`/`END` echo lines a mainframe SYSTSPRT would also contain are not produced and not compared.
- Migrated side: `bin/run-migrated.sh` rebuilds a fresh `carddemo_parity` database for each case. It lets Flyway create the schema, then runs the same unmodified seed file through updatable views named `CARDDEMO.*`, and then runs the jar with `--input=golden/<case>/inputs --output=migrated-out/<case>`.

## Precompiler deviations (why some batch cases stay not measured)
- ocesql returns SQLCODE 0 for a searched UPDATE or DELETE that matches no rows, where Db2 returns +100 (`evidence/ocesql-sqlcode-probe.txt`). Any case with an unknown code would therefore produce a golden Db2 would not, so those cases are not measured.
- Negative SQLCODEs come from ocesql's own mapping, not Db2's (-803, -532). After an error PostgreSQL also aborts the whole transaction, where Db2 rolls back only the failing statement. SQL-error cases are not measured.
- Every generated `CALL "OCESQL..."` sets RETURN-CODE, so an SQL statement after an error record resets the step's return code from 4 to 0 (`evidence/ocesql-return-code-probe.txt`). Whether Db2's DSNHLI does the same can only be checked on a mainframe. The measured cases put error records last, and the question is case `poc-mnttrdb2-rc-after-error` (not measured).

## Cases

| Case | Entry point | Measured | Records / needs | Rules |
|---|---|---|---|---|
| poc-mnttrdb2-add | job MNTTRDB2 / COBTUPDT | **yes** (golden) | `A10PROMOTIONAL CREDIT`; `A11CHARGEBACK` | BR-COBTUPDT-001, BR-COBTUPDT-003, BR-COBTUPDT-014 |
| poc-mnttrdb2-update | job MNTTRDB2 / COBTUPDT | **yes** (golden) | `U06REVERSAL`; `U05REFUND ISSUED TO CARD` | BR-COBTUPDT-001, BR-COBTUPDT-004, BR-COBTUPDT-014 |
| poc-mnttrdb2-add-delete | job MNTTRDB2 / COBTUPDT | **yes** (golden) | `A12TEMPORARY TYPE`; `D12` | BR-COBTUPDT-001, BR-COBTUPDT-003, BR-COBTUPDT-005, BR-COBTUPDT-014 |
| poc-mnttrdb2-comment | job MNTTRDB2 / COBTUPDT | **yes** (golden) | `* COMMENT LINE`; `A13CASH BACK`; `*U01IGNORED UPDATE` | BR-COBTUPDT-001, BR-COBTUPDT-003, BR-COBTUPDT-014 |
| poc-mnttrdb2-invalid-action | job MNTTRDB2 / COBTUPDT | **yes** (golden) | `A16BALANCE TRANSFER`; `X14UNKNOWN ACTION`; `a15LOWER CASE ADD` | BR-COBTUPDT-001, BR-COBTUPDT-002, BR-COBTUPDT-003, BR-COBTUPDT-008, BR-COBTUPDT-014 |
| poc-mnttrdb2-blank-action | job MNTTRDB2 / COBTUPDT | **yes** (golden) | `A17FEE REVERSAL`; `(blank)` | BR-COBTUPDT-002, BR-COBTUPDT-008, BR-COBTUPDT-014 |
| poc-mnttrdb2-empty-input | job MNTTRDB2 / COBTUPDT | **yes** (golden) | (empty file) | BR-COBTUPDT-014 |
| poc-mnttrdb2-unvalidated-code | job MNTTRDB2 / COBTUPDT | **yes** (golden) | `AABALPHA CODE`; `A18`; `A 5LEADING BLANK CODE` | BR-COBTUPDT-003, BR-COBTUPDT-009, BR-COBTUPDT-014 |
| poc-mnttrdb2-mixed | job MNTTRDB2 / COBTUPDT | **yes** (golden) | `A20STATEMENT FEE`; `U20ANNUAL STATEMENT FEE`; `*`; `U07ADJUSTMENT`; `D20`; `Q21BAD` | BR-COBTUPDT-001, BR-COBTUPDT-002, BR-COBTUPDT-003, BR-COBTUPDT-004, BR-COBTUPDT-005, BR-COBTUPDT-008, BR-COBTUPDT-014 |
| poc-mnttrdb2-not-found | job MNTTRDB2 / COBTUPDT | no: NOT MEASURED | Db2 SQLCODE +100 on searched UPDATE/DELETE of zero rows (Open-COBOL-ESQL 1.4.0 returns SQLCODE 0, measured in evidence/ocesql-sqlcode-probe.txt) | BR-COBTUPDT-006, BR-COBTUPDT-010 |
| poc-mnttrdb2-sql-error | job MNTTRDB2 / COBTUPDT | no: NOT MEASURED | Db2 negative SQLCODE values (-803 duplicate key, -532 delete restrict) and statement-level rollback; PostgreSQL via Open-COBOL-ESQL gives different codes and aborts the whole transaction | BR-COBTUPDT-007, BR-COBTUPDT-011 |
| poc-mnttrdb2-rc-after-error | job MNTTRDB2 / COBTUPDT | no: NOT MEASURED | Db2 language interface (DSNHLI) behaviour for the RETURN-CODE special register: under Open-COBOL-ESQL every SQL statement's CALL resets RETURN-CODE to 0, so an error record followed by any SQL statement ends with RC 0 there (evidence/ocesql-return-code-probe.txt); whether Db2 does the same needs a mainframe run | BR-COBTUPDT-008, BR-COBTUPDT-016 |
| poc-mnttrdb2-open-failure | job MNTTRDB2 / COBTUPDT | no: NOT MEASURED | Legacy never reaches end of file when INPFILE fails to open (non-terminating loop); the step outcome depends on the operator/TIME limit | BR-COBTUPDT-012, BR-COBTUPDT-013 |
| poc-tranextr-unload | job TRANEXTR (DSNTIAUL) | no: NOT MEASURED | Db2 utility DSNTIAUL | - |
| poc-ctli-list | CICS CTLI / COTRTLIC | no: NOT MEASURED | CICS translator and runtime (EXEC CICS, BMS COTRTLI); Db2 | - |
| poc-ctli-delete | CICS CTLI / COTRTLIC | no: NOT MEASURED | CICS; Db2 | - |
| poc-cttu-add | CICS CTTU / COTRTUPC | no: NOT MEASURED | CICS translator and runtime (EXEC CICS, BMS COTRTUP); Db2 | - |
| poc-cttu-update | CICS CTTU / COTRTUPC | no: NOT MEASURED | CICS; Db2 | - |
| poc-cdra-account-inquiry | CICS CDRA / COACCT01 (MQ-triggered) | no: NOT MEASURED | CICS (RETRIEVE, READ FILE ACCTDAT); IBM MQ (MQOPEN/MQGET/MQPUT, CMQ* copybooks) | - |
| poc-cdrd-date-inquiry | CICS CDRD / CODATE01 (MQ-triggered) | no: NOT MEASURED | CICS (ASKTIME/FORMATTIME); IBM MQ | - |

## Rule coverage
Of the 33 approved rules, 4 are covered by at least one measured case and **29 are not covered**. The 86 rules still `proposed` are not counted. In phase 6, rule-derived unit tests cover every approved rule in the Java, but **those tests are not parity**.

| Rule | Title | Covering measured case(s) |
|---|---|---|
| BR-COACCT01-005 | Request and reply queue open failures stop the transaction | none measured |
| BR-COACCT01-010 | Invalid-request reply text | none measured |
| BR-COACCT01-017 | Reply put failure: error record and transaction ends | none measured |
| BR-COBTUPDT-001 | Action code selects the transaction-type maintenance operation | poc-mnttrdb2-add, poc-mnttrdb2-update, poc-mnttrdb2-add-delete, poc-mnttrdb2-comment, poc-mnttrdb2-invalid-action, poc-mnttrdb2-mixed |
| BR-COBTUPDT-003 | Add creates a new transaction type | poc-mnttrdb2-add, poc-mnttrdb2-add-delete, poc-mnttrdb2-comment, poc-mnttrdb2-invalid-action, poc-mnttrdb2-unvalidated-code, poc-mnttrdb2-mixed |
| BR-COBTUPDT-004 | Update replaces the description of an existing transaction type | poc-mnttrdb2-update, poc-mnttrdb2-mixed |
| BR-COBTUPDT-005 | Delete removes a transaction type | poc-mnttrdb2-add-delete, poc-mnttrdb2-mixed |
| BR-COBTUPDT-006 | Update or delete of an unknown code is reported as not found | none measured |
| BR-CODATE01-001 | Requests are read from the queue that triggered the transaction | none measured |
| BR-CODATE01-009 | Error report layout | none measured |
| BR-CODATE01-010 | Any messaging failure is reported and ends the service | none measured |
| BR-COTRTLIC-001 | Fresh start of the transaction type list | none measured |
| BR-COTRTLIC-005 | Returning from the add/edit screen restarts the list | none measured |
| BR-COTRTLIC-008 | Changing the type filter restarts paging | none measured |
| BR-COTRTLIC-010 | Changing the description filter restarts paging | none measured |
| BR-COTRTLIC-011 | Filters that match nothing are rejected | none measured |
| BR-COTRTLIC-014 | Next-page availability by look-ahead | none measured |
| BR-COTRTLIC-015 | Page down (F8) | none measured |
| BR-COTRTLIC-016 | Page up (F7) | none measured |
| BR-COTRTLIC-020 | Only one row action per interaction | none measured |
| BR-COTRTLIC-021 | Which error message wins when several edits fail | none measured |
| BR-COTRTLIC-022 | Paging discards row selections | none measured |
| BR-COTRTLIC-023 | Delete needs a two-step confirmation | none measured |
| BR-COTRTLIC-024 | F10 confirms only if nothing changed since the prompt | none measured |
| BR-COTRTLIC-028 | Update needs a two-step confirmation with inline editing | none measured |
| BR-COTRTLIC-033 | Filters are locked while a row action is pending | none measured |
| BR-COTRTLIC-034 | Empty-result message | none measured |
| BR-COTRTLIC-035 | Info line hint and centring | none measured |
| BR-COTRTLIC-038 | Screen header content | none measured |
| BR-COTRTUPC-008 | Two-step save: validate, then confirm with F5 | none measured |
| BR-COTRTUPC-016 | Delete the displayed transaction type | none measured |
| BR-COTRTUPC-019 | Automatic restart after a finished outcome | none measured |
| BR-COTRTUPC-022 | Screen header, information line and error line content | none measured |

## Known gaps
- CICS and MQ programs (COTRTLIC, COTRTUPC, COACCT01, CODATE01) have no measured parity. Measuring them needs CICS COMMAREA/BMS captures and MQ message captures from the mainframe, or a licensed rehosting runtime.
- BR-COBTUPDT-006 (not found) is approved but not measured, because of the SQLCODE +100 deviation.
- End-of-run table contents are not compared. The legacy run is not committed (ocesql leaves the transaction open at STOP RUN and PostgreSQL rolls it back), so only SYSTSPRT and the return code are compared.
- CODATE01's reply is the current system date and time. Even with captures, it would need a pinned clock in the migrated service.
- COACCT01 reads ACCTDATA, which stays the legacy system of record. A migrated parity run would need the same ACCTDATA snapshot as the capture.

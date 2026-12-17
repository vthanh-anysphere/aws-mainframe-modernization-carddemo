# Parity harness: scope `poc`

Status: 16 cases defined, **7 measured** (all COBTUPDT), 9 not measured. Programs in a measured case: 1 of 5 (COBTUPDT). No production captures exist in the export, so every golden comes from re-running the unmodified legacy program.

## How goldens are produced (`bin/run-legacy.sh`)
- **Program:** `app/app-transaction-type-db2/cbl/COBTUPDT.cbl`, unmodified, compiled with GnuCOBOL 3.1.2 (`cobc -std=ibm`).
- **Embedded SQL:** Open-COBOL-ESQL built from source at commit `e116b6a`, installed in `/opt/ocesql`, running against PostgreSQL 16.
- **Database per case:** a fresh database built from the legacy DDL (`ddl/TRNTYPE.ddl`, `ddl/TRNTYCAT.ddl`) and the legacy load control files (`ctl/DB2LTTYP.ctl`: 7 types; `ctl/DB2LTCAT.ctl`: 18 categories).
- **Mechanical SQL translation only:**
  - `SYSIBM.SYSDUMMY1` is provided as a view.
  - Db2's named-constraint `FOREIGN KEY <name> (...)` becomes `FOREIGN KEY (...)`.
- **Step stand-in:** `bin/legacy-harness/DSNRUN.cbl` replaces the `DSN RUN PROGRAM(COBTUPDT)` step of MNTTRDB2 (`jcl/MNTTRDB2.jcl:21`). It connects, CALLs COBTUPDT, and commits at normal end through a `CBL_EXIT_PROC` exit procedure, as Db2 commits when the step ends normally.
- **DCLGEN workaround:** the include `DCLTRTYP` is copied into the build directory with its `EXEC SQL DECLARE ... TABLE` block commented out, because Open-COBOL-ESQL cannot parse it and the block generates no code.
- **Read-only goldens:** existing golden outputs are never regenerated (the script skips them and makes them read-only).

## Case contract
Every case follows parity-case/v1. Manifests and inputs live in `modernization/parity/cases/<case>/` and are copied to `golden/<case>/inputs/`.

Batch outputs, at the top of each case:
- `SYSOUT.txt`: the DISPLAY log, line format, ascii.
- `TRANSACTION_TYPE.txt`: the table after the run, one `tr_type|tr_description` line per row ordered by `tr_type`, with trailing spaces kept.
- `RETURN_CODE.txt`: the step return code.

Input `INPFILE.DAT` is fixed 53-byte records with no newlines (`record_length` 53).

`parity.config.json` has no normalisations: the output has no clocks, job ids or counters.

## Cases
| Case | Program | Measured | What it exercises | Approved rules |
|---|---|---|---|---|
| poc-add-new-types | COBTUPDT | yes | 2 adds | 001, 002, 010 |
| poc-update-existing | COBTUPDT | yes | 2 updates of seeded types | 001, 002, 005, 010 |
| poc-add-then-delete | COBTUPDT | yes | add then delete of a type with no categories | 001, 002, 006, 010 |
| poc-comment-lines | COBTUPDT | yes | `*` lines skipped | 001, 002, 010 |
| poc-invalid-action-last | COBTUPDT | yes | unknown action `X` after a good add, RC 4 | 001, 002, 010 |
| poc-invalid-action-lowercase | COBTUPDT | yes | lower-case `a` rejected, RC 4 | 001, 002, 010 |
| poc-mixed-batch | COBTUPDT | yes | comment, add, update, add, delete, update | 001, 002, 005, 006, 010 |
| poc-update-missing | COBTUPDT | no: Open-COBOL-ESQL returns SQLCODE 0 instead of +100 for a zero-row UPDATE | `No records found.`, RC 4 | 001, 002, 007, 010 |
| poc-delete-missing | COBTUPDT | no: same trap for DELETE | `No records found.`, RC 4 | 001, 002, 007, 010 |
| poc-duplicate-add | COBTUPDT | no: SQLCODE -403 instead of Db2 -803 | duplicate key message | 001, 002, 008, 010 |
| poc-delete-referenced | COBTUPDT | no: SQLCODE -400 instead of Db2 -532 | FK refusal message | 001, 002, 008, 010 |
| poc-error-then-continue | COBTUPDT | no: PostgreSQL aborts the whole transaction after an error; Db2 fails one statement | continue after error, message tail (BR-COBTUPDT-009) | 001, 002, 008, 010 |
| poc-ctli-list-first-page | COTRTLIC | no: needs CICS + Db2 | first page of the list | all 9 approved COTRTLIC rules |
| poc-cttu-add-type | COTRTUPC | no: needs CICS + Db2 | lookup, add with F5 | all 9 approved COTRTUPC rules |
| poc-cdra-account-inquiry | COACCT01 | no: needs CICS + IBM MQ | INQA request/reply | all 4 approved COACCT01 rules |
| poc-cdrd-date-request | CODATE01 | no: needs CICS + IBM MQ | date request/reply | both approved CODATE01 rules |

Evidence for the Open-COBOL-ESQL differences: `modernization/parity/poc/evidence/ocesql-vs-db2.txt` (the unmodified COBTUPDT run against PostgreSQL for each trap).

## Rule coverage
- Approved rules exercised by a measured case: BR-COBTUPDT-001, -002, -005, -006, -010 (5 of 31 approved).
- Approved rules only in not-measured cases: BR-COBTUPDT-007, -008, and all 24 approved rules of COTRTLIC, COTRTUPC, COACCT01 and CODATE01. Phase 6 unit tests cover them; parity does not.
- Rules with open questions (101, status proposed) are not listed in case manifests. Several are exercised anyway by the measured cases (for example BR-COBTUPDT-004 add, -003 unknown action).

## Known gaps
- **No Db2:** error paths (+100, -803, -532, statement-level rollback) need a run on Db2 or a Db2-compatible engine. The not-measured COBTUPDT cases already have inputs, ready for that run.
- **No CICS or MQ:** the four online programs have no recordings and no runtime here.
- **Phase 7 ceiling:** functional parity counts not-measured cases as failing, so the best possible score for this scope is 7 / 16 = 43.75%, below the 95% threshold. Phase 7 is expected to fail its gate and must not be approved.

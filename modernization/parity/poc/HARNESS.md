# Parity harness: scope `poc`

Golden command: `bin/run-legacy.sh` (parity.goldenCommand). Migrated command:
`bin/run-migrated.sh` (parity.actualCommand, phase 6). Both read the same
`golden/<case>/inputs/case.json` manifests (parity-case/v1).

Every golden output below was produced by running the **unmodified legacy
COBTUPDT** (`app/app-transaction-type-db2/cbl/COBTUPDT.cbl`, git blob checked
by `bin/legacy/build.sh` before every build). No output was written by hand,
from the Java, or from any source other than the legacy run.

## How the legacy run works

| Piece | Legacy | Harness stand-in |
|---|---|---|
| Job step | `MNTTRDB2` STEP1, `IKJEFT01` + `DSN SYSTEM(DAZ1) RUN PROGRAM(COBTUPDT) PLAN(CARDDEMO)` (`jcl/MNTTRDB2.jcl:21-30`) | `bin/legacy/DSNRUN.cbl`: CONNECT, register commit exit procedure, `CALL 'COBTUPDT'` |
| Db2 precompile | DSNHPC + DBRM bind | Open-COBOL-ESQL 1.4.0 (`ocesql`, built from source commit e116b6a) |
| Db2 subsystem DAZ1 | Db2 for z/OS | PostgreSQL 16.16, fresh database per case (`bin/legacy/db-setup.sh`) |
| Schema | `ddl/TRNTYPE.ddl`, `ddl/TRNTYCAT.ddl` | same files; only Db2's `FOREIGN KEY <name> (...)` is rewritten to `CONSTRAINT <name> FOREIGN KEY (...)` |
| Seed data | `ctl/DB2LTTYP.ctl` (7 types), `ctl/DB2LTCAT.ctl` (18 categories) | same files, run as is (`SYSIBM.SYSDUMMY1` created as a one-row table) |
| DCLGEN | `dcl/DCLTRTYP.dcl` | harness copy with the declarative `EXEC SQL DECLARE ... TABLE` commented out (ocesql 1.4 cannot parse it; no runtime effect in Db2) |
| `INPFILE` | `DSN=INPFILE`, RECFM F, LRECL 53 (`COBTUPDT.cbl:39-46`) | `golden/<case>/inputs/INPFILE.dat`, 53-byte fixed records, ASCII, no newlines |
| `SYSTSPRT` | SYSOUT | `SYSTSPRT.txt` (stdout of the run) |
| Step return code | JES condition code | `RETURN-CODE.txt` (process exit status) |
| Table after the step | Db2 table | `TRANSACTION_TYPE.txt`, written by `bin/dump-transaction-type.sh` (`TR_TYPE|TR_DESCRIPTION|OCTET_LENGTH`, byte order). The migrated runner uses the same script on its own database. |

### Harness assumptions (open questions)

- **OQ-5-1 commit at normal end.** COBTUPDT issues no COMMIT or ROLLBACK
  (BR-COBTUPDT-013) and ends with `STOP RUN` inside the called program
  (`COBTUPDT.cbl:99`), so the stand-in cannot commit after the CALL. It
  registers `DSNCOMIT` with `CBL_EXIT_PROC`, which commits when the run unit
  ends. This assumes DSN RUN commits on normal program end. A mainframe run of
  `poc-cobtupdt-invalid-action-last` would confirm it.
- **OQ-5-2 DISPLAY destination.** The step has `SYSTSPRT` and no `SYSOUT` DD;
  the harness treats DISPLAY output as the `SYSTSPRT` content.
- **OQ-5-3 RETURN-CODE after an SQL call.** Under ocesql each runtime CALL sets
  RETURN-CODE, so a successful statement after a rejected record turns return
  code 4 back into 0 (probe below). What the Db2 DSNHLI call does is not known
  here; cases that depend on it are not measured.
- **Code page.** Inputs and outputs are ASCII (readiness OQ-0-1). An EBCDIC
  capture would need `encoding: cp037` manifests and a re-run.

### ocesql vs Db2 probes (why some cases are not measured)

Run with the same harness against throwaway databases on 2026-12-18 (MST):

| Input | ocesql + PostgreSQL | Db2 (from COBTUPDT's own handling) |
|---|---|---|
| `U55` (no such row) | SQLCODE 0, "RECORD UPDATED SUCCESSFULLY", rc 0 | +100, "No records found.", rc 4 |
| `D55` (no such row) | SQLCODE 0, "RECORD DELETED SUCCESSFULLY", rc 0 | +100, rc 4 |
| `A01` (duplicate) then `A09` | -403, then -400 for `A09` (transaction aborted), nothing committed | -803; `A09` inserted and committed |
| `D07` (has categories) | -400, transaction aborted | -532 |
| `X01` then `A09` | rc 4 reset to 0 by the INSERT's CALL | unknown (OQ-5-3) |

## Cases

Measured (10) and not measured (7) batch cases for COBTUPDT; one not-measured
online case for each CICS program (4). 21 cases in total. `python3 tools/parity_cases.py check
--golden golden --cases 'poc-*'` reports 0 errors.

| Case | Program | Job / transaction | Measured | Input records | Legacy rc | Reason (not measured) |
|---|---|---|---|---|---|---|
| `poc-coacct01-account-inquiry` | COACCT01 | CDRA | no | - | - | needs a CICS runtime and IBM MQ (MQGET/MQPUT on the request/reply queues); neither is available in this run |
| `poc-cobtupdt-add-then-delete` | COBTUPDT | MNTTRDB2 | yes | 2 | 0 |  |
| `poc-cobtupdt-add` | COBTUPDT | MNTTRDB2 | yes | 3 | 0 |  |
| `poc-cobtupdt-blank-action` | COBTUPDT | MNTTRDB2 | yes | 1 | 4 |  |
| `poc-cobtupdt-comments` | COBTUPDT | MNTTRDB2 | yes | 2 | 0 |  |
| `poc-cobtupdt-delete-not-found` | COBTUPDT | MNTTRDB2 | no | 1 | - | a searched DELETE that matches no row returns SQLCODE 0 under ocesql, where Db2 returns +100 |
| `poc-cobtupdt-delete-with-categories` | COBTUPDT | MNTTRDB2 | no | 1 | - | the ON DELETE RESTRICT violation gives SQLCODE -400 (Db2: -532) and aborts the transaction |
| `poc-cobtupdt-duplicate-add` | COBTUPDT | MNTTRDB2 | no | 2 | - | a duplicate key gives SQLCODE -403 (Db2: -803), PostgreSQL then aborts the transaction so the next statement fails with -400 and nothing is committed; Db2 keeps the later insert |
| `poc-cobtupdt-empty-input` | COBTUPDT | MNTTRDB2 | yes | 0 | 0 |  |
| `poc-cobtupdt-invalid-action-last` | COBTUPDT | MNTTRDB2 | yes | 3 | 4 |  |
| `poc-cobtupdt-lowercase-action` | COBTUPDT | MNTTRDB2 | yes | 1 | 4 |  |
| `poc-cobtupdt-mixed` | COBTUPDT | MNTTRDB2 | yes | 6 | 0 |  |
| `poc-cobtupdt-open-failure` | COBTUPDT | MNTTRDB2 | no | - | - | input dataset missing: the program reports OPEN FILE NOT OK and then READs an unopened file (BR-COBTUPDT-014, possible endless loop); not run so the harness can't hang |
| `poc-cobtupdt-rc-after-error` | COBTUPDT | MNTTRDB2 | no | 2 | - | each ocesql runtime CALL sets RETURN-CODE, so a later successful statement turns return code 4 back into 0; what Db2's DSNHLI call does to RETURN-CODE is not known here (OQ-5-3) |
| `poc-cobtupdt-read-error` | COBTUPDT | MNTTRDB2 | no | - | - | a non-EOF read error (for example a wrong-length record on z/OS) cannot be produced faithfully with GnuCOBOL sequential files |
| `poc-cobtupdt-unvalidated-fields` | COBTUPDT | MNTTRDB2 | yes | 3 | 0 |  |
| `poc-cobtupdt-update-not-found` | COBTUPDT | MNTTRDB2 | no | 1 | - | a searched UPDATE that matches no row returns SQLCODE 0 under ocesql, where Db2 returns +100 ('No records found.', return code 4) |
| `poc-cobtupdt-update` | COBTUPDT | MNTTRDB2 | yes | 2 | 0 |  |
| `poc-codate01-date-inquiry` | CODATE01 | CDRD | no | - | - | needs a CICS runtime and IBM MQ (MQGET/MQPUT on the request/reply queues); neither is available in this run |
| `poc-cotrtlic-list-page` | COTRTLIC | CTLI | no | - | - | needs a CICS runtime with Db2 attach; none is available off-mainframe in this run |
| `poc-cotrtupc-maintain` | COTRTUPC | CTTU | no | - | - | needs a CICS runtime with Db2 attach; none is available off-mainframe in this run |

## Rule coverage

| Program | Rules | Exercised by a measured case | Named only by not-measured cases | In no case |
|---|---|---|---|---|
| COACCT01 | 22 | 0 | 22 | 0 |
| COBTUPDT | 18 | 14 | 4 | 0 |
| CODATE01 | 17 | 0 | 17 | 0 |
| COTRTLIC | 34 | 0 | 34 | 0 |
| COTRTUPC | 46 | 0 | 46 | 0 |

COBTUPDT rules with no measured case: BR-COBTUPDT-010, BR-COBTUPDT-011, BR-COBTUPDT-014, BR-COBTUPDT-016 (SQL error, not-found and open/read failure paths: see the probes above).

## Known gaps

- No Db2 for z/OS capture: every SQL error path is unmeasured.
- No CICS or MQ runtime: COTRTLIC, COTRTUPC, COACCT01 and CODATE01 have
  not-measured cases only.
- The seed data comes from the legacy load cards, not a production unload.

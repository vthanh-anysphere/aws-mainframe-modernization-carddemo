# Parity harness: scope poc

Golden command: `bin/run-legacy.sh`. Actual command: `bin/run-migrated.sh`. Both read the manifests in
`golden/<case>/inputs/case.json`, authored in `modernization/parity/cases/<case>/`.

## How the goldens are produced

Only COBTUPDT (job MNTTRDB2, step STEP1) can run off-mainframe here. `bin/run-legacy.sh` compiles the
unmodified `app/app-transaction-type-db2/cbl/COBTUPDT.cbl` with GnuCOBOL 4.0-early-dev (`-std=ibm`, so
`ASSIGN TO INPFILE` reads the `DD_INPFILE` variable) after precompiling it with Open-COBOL-ESQL 1.4. Its
Db2 tables are PostgreSQL 16 tables in schema `carddemo` (`harness/legacy/db2-schema.sql`, a rendering of
`ctl/DB2CREAT.ctl`), seeded per case from `seed.sql` (the rows of `ctl/DB2LTTYP.ctl` and `ctl/DB2LTCAT.ctl`).

Harness adaptations, none of which touch the legacy source tree:

| Adaptation | Why |
|---|---|
| `harness/legacy/DSNRUN.cbl` connects, calls COBTUPDT, then `STOP RUN` | Plays `DSN SYSTEM(DSN) RUN PROGRAM(COBTUPDT)` from `jcl/MNTTRDB2.jcl`; COBTUPDT has no CONNECT. |
| `harness/legacy/dsnexit.c` commits at normal end | Db2 commits the unit of work when a TSO batch program ends normally (BR-COBTUPDT-011); Open-COBOL-ESQL leaves it open. |
| `OCDB_PG_IGNORE_ERROR=Y` | Gives Db2's statement-level rollback: one failed statement doesn't abort the transaction. |
| Build copy of `DCLTRTYP` has `EXEC SQL DECLARE ... TABLE` commented out | Open-COBOL-ESQL rejects DECLARE TABLE; Db2 uses it only for precompile checks. |

## Outputs of a measured case

| File | Content |
|---|---|
| `SYSTSPRT.txt` | The program's DISPLAY output, one line each (TSO batch prints DISPLAY on SYSTSPRT). |
| `TRANSACTION_TYPE.dat` | The table after the run: `TR-TYPE X(2)`, description length `9(2)`, `TEXT X(50)`; inline layout in `parity.config.json`. Row order (key, byte order) is the harness's. |
| `RETURN-CODE.txt` | The job step's return code. |

TRANSACTION_TYPE_CATEGORY is not dumped: no measured case can change it (deletes of referenced types are not measured).

No normalisations: the program prints no dates, times or job ids.

## Cases

| Case | Measured | Rules | Notes |
|---|---|---|---|
| poc-cobtupdt-add | yes | 001 002 004 011 | short, full-width and 1-character descriptions; stored untrimmed |
| poc-cobtupdt-update | yes | 001 002 005 011 | |
| poc-cobtupdt-delete | yes | 002 004 006 011 | type with no category rows |
| poc-cobtupdt-comment-invalid | yes | 002 003 008 012 | `*`, `X`, lower-case `a`, blank action; ends RC 4 |
| poc-cobtupdt-error-then-sql | yes | 003 004 011 012 | invalid action then an add; ends RC 0 |
| poc-cobtupdt-unvalidated-code | yes | 004 005 009 | letters and blanks accepted as type codes |
| poc-cobtupdt-empty | yes | 010 011 | empty INPFILE |
| poc-cobtupdt-mixed | yes | 001 002 004 005 006 011 012 | realistic maintenance run |
| poc-cobtupdt-duplicate-add | no | 003 007 | emulator returns SQLCODE -403, Db2 -803 |
| poc-cobtupdt-update-missing | no | 003 005 | emulator returns 0 for an update of no rows, Db2 +100 |
| poc-cobtupdt-delete-missing | no | 003 006 | same for delete |
| poc-cobtupdt-delete-referenced | no | 006 007 | emulator -400, Db2 -532 |
| poc-cobtupdt-message-remnant | no | 007 008 | needs a Db2 SQLCODE in the message text |
| poc-cobtupdt-open-failure | no | 010 | GnuCOBOL loops forever; z/OS abends |
| poc-cotrtlic-list-page | no | COTRTLIC 008 009 015 | needs CICS and Db2 |
| poc-cotrtupc-update | no | COTRTUPC 010 027 | needs CICS and Db2 |
| poc-coacct01-inquiry | no | COACCT01 004 005 007 | needs CICS and IBM MQ |
| poc-codate01-date | no | CODATE01 004 006 | needs CICS and IBM MQ |

18 cases, 8 measured. Even with every measured case passing, functional parity is 8/18 = 44%, below the
95% threshold: the phase 7 gate cannot pass for this scope without a CICS/MQ runtime and a Db2 golden.

## Rule coverage

| Program | Rules | Named by a case | Exercised by a measured case |
|---|---|---|---|
| COBTUPDT | 12 | 12 | 11 (not 007) |
| COTRTLIC | 43 | 3 | 0 |
| COTRTUPC | 45 | 2 | 0 |
| COACCT01 | 15 | 3 | 0 |
| CODATE01 | 11 | 2 | 0 |

## What the harness found

- **Return code (BR-COBTUPDT-012, added in this phase).** Phase 3 said an error leaves RC 4. Every later
  `EXEC SQL` is a CALL that overwrites RETURN-CODE, so the job ends RC 4 only when no SQL ran after the
  last error (`comment-invalid` RC 4, `error-then-sql` RC 0). Rules re-approved through gate 3.
- **Open failure (BR-COBTUPDT-010).** With INPFILE missing, GnuCOBOL reports status 35 and the read loop
  never ends. The harness wraps every run in `timeout 60`.
- **Emulator gaps.** Open-COBOL-ESQL on PostgreSQL returns different SQLCODEs from Db2 (-403 for -803,
  -400 for -532) and 0 instead of +100 for an update or delete of no rows. Cases that depend on them are
  not measured instead of carrying emulator-specific goldens.

## Known gaps

- No golden from real Db2 or z/OS; the GnuCOBOL emulation is the only legacy runtime.
- EBCDIC: inputs and outputs are ASCII. COBTUPDT does no arithmetic or collation on them, so the bytes match.
- No online (CICS/MQ) characterization: COTRTLIC, COTRTUPC, COACCT01 and CODATE01 have request sketches only.

Setup: `apt install gnucobol4 postgresql-16`, build Open-COBOL-ESQL from source into `/usr/local`, and copy
its `copy/sqlca.cbl` to `/usr/local/share/open-cobol-esql/copy/` (or set `OCESQL_COPY`).

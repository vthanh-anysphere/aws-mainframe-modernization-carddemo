# Parity exceptions: scope `poc`

_Phase 7. No measured case fails (9/9 byte-for-byte, no normalisations). This file records what the headline number does not cover. Decision owner for every item below: Avery Quinn (repo owner)._

## Read the headline with this
- **Functional parity 100% (9/9)** covers **one program of five** (COBTUPDT, job MNTTRDB2) and **4 of 33 approved rules**. `tools/parity.py` divides by measured cases only, so the 11 not-measured cases do not lower the number.
- Not measured, by cause:
  - **CICS + Db2**: COTRTLIC (CTLI) and COTRTUPC (CTTU). Cases `poc-ctli-list`, `poc-ctli-delete`, `poc-cttu-add`, `poc-cttu-update`.
  - **CICS + IBM MQ**: COACCT01 (CDRA) and CODATE01 (CDRD). Cases `poc-cdra-account-inquiry`, `poc-cdrd-date-inquiry`.
  - **Db2 utility DSNTIAUL** (job TRANEXTR): case `poc-tranextr-unload`.
  - **Precompiler deviations** in COBTUPDT paths:
    - `poc-mnttrdb2-not-found` (SQLCODE +100).
    - `poc-mnttrdb2-sql-error` (Db2 negative SQLCODEs and statement-level rollback).
    - `poc-mnttrdb2-rc-after-error` (does Db2's DSNHLI reset RETURN-CODE?).
  - **Non-terminating legacy behaviour**: `poc-mnttrdb2-open-failure`.

## Items for morning review
| # | Item | Root cause | Decision needed |
|---|---|---|---|
| 1 | DCLGEN `DCLTRTYP` used with `DECLARE TABLE` commented out in the golden build | ocesql cannot parse `DECLARE TABLE`; in Db2 it only drives precompile-time checks | Accept as a harness adaptation (it is not an output normalisation) |
| 2 | Return code after an error record followed by SQL | Under ocesql every SQL CALL resets RETURN-CODE. The Java keeps 4 (BR-COBTUPDT-008). | Confirm Db2 behaviour on a mainframe run |
| 3 | Not-found update/delete (approved BR-COBTUPDT-006) | ocesql returns SQLCODE 0 where Db2 returns +100; the Java emulates Db2 (+100 gives "No records found.", RC 4) | Capture a mainframe run, or accept unit-test coverage only |
| 4 | Open failure | Legacy loops forever. The Java writes `OPEN FILE NOT OK` and RC `ABEND`. | Keep the Java behaviour, or reproduce the loop |

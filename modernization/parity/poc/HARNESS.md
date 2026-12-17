# Parity harness: scope `poc`

_Phase 5. Cases, how goldens are produced, rule coverage and known gaps. Run `bin/run-legacy.sh poc` to reproduce everything on this page._

## Summary
- **Golden cases produced: 0. Cases not measured: 8.** Every program in the scope depends on Db2, CICS or IBM MQ. None of them can run outside a mainframe, so no golden output can be produced on this VM. Per the run's integrity rule, these cases are reported as **not measured** and nothing is synthesised. Goldens are never derived from the Java.
- Evidence: GnuCOBOL 3.1.2 (`cobc -std=ibm -fsyntax-only` with the scope's copybook folders) rejects all five programs. The logs are in `evidence/`:
  - COBTUPDT: `SQLCA` and `EXEC SQL` (Db2 precompiler needed), `evidence/cobc-COBTUPDT.log`.
  - COTRTLIC and COTRTUPC: `DFHAID`, `DFHBMSCA` and `EXEC CICS` (CICS translator needed), plus `EXEC SQL`.
  - COACCT01 and CODATE01: IBM MQ copybooks `CMQ*` (not in the export) and `EXEC CICS`.
- Normalisations: **none** (`modernization/parity/parity.config.json` is empty). Nothing needs flagging for morning review.

## How goldens would be produced
- Batch, if a case were runnable: `bin/run-legacy.sh <scope>` compiles with `cobc -std=ibm -I app/cpy -I app/cpy-bms -I app/app-transaction-type-db2/cpy -I app/app-transaction-type-db2/cpy-bms -I app/app-transaction-type-db2/dcl`. The export has no CBL/PROCESS cards, so TRUNC, ARITH and NUMPROC are the GnuCOBOL `-std=ibm` defaults. The script would run against pinned inputs under `golden/<case>/inputs/` and write outputs to `golden/<case>/`.
- What would make the `poc` cases measurable, none of which is available on this VM:
  - Production captures: the MNTTRDB2 INPFILE plus before and after unloads of TRANSACTION_TYPE.
  - CICS COMMAREA and BMS map captures for CTLI and CTTU.
  - MQ request and reply message captures for CDRA and CDRD.
  - Alternatively, a z/OS test LPAR or a licensed rehosting runtime with Db2, CICS and MQ.

## Cases
| Case | Entry point | Measurable here | Needs | Evidence |
|---|---|---|---|---|
| poc-cobtupdt-maint | job MNTTRDB2 / COBTUPDT | no: NOT MEASURED | Db2 (EXEC SQL, SQLCA, DCLGEN); DSN RUN under IKJEFT01 | `modernization/parity/poc/evidence/cobc-COBTUPDT.log` |
| poc-tranextr-unload | job TRANEXTR (DSNTIAUL) | no: NOT MEASURED | Db2 utility DSNTIAUL | `app/app-transaction-type-db2/jcl/TRANEXTR.jcl:88` |
| poc-ctli-list | CICS CTLI / COTRTLIC | no: NOT MEASURED | CICS translator and runtime (EXEC CICS, BMS COTRTLI); Db2 | `modernization/parity/poc/evidence/cobc-COTRTLIC.log` |
| poc-ctli-delete | CICS CTLI / COTRTLIC | no: NOT MEASURED | CICS; Db2 | `modernization/parity/poc/evidence/cobc-COTRTLIC.log` |
| poc-cttu-add | CICS CTTU / COTRTUPC | no: NOT MEASURED | CICS translator and runtime (EXEC CICS, BMS COTRTUP); Db2 | `modernization/parity/poc/evidence/cobc-COTRTUPC.log` |
| poc-cttu-update | CICS CTTU / COTRTUPC | no: NOT MEASURED | CICS; Db2 | `modernization/parity/poc/evidence/cobc-COTRTUPC.log` |
| poc-cdra-account-inquiry | CICS CDRA / COACCT01 (MQ-triggered) | no: NOT MEASURED | CICS (RETRIEVE, READ FILE ACCTDAT); IBM MQ (MQOPEN/MQGET/MQPUT, CMQ* copybooks) | `modernization/parity/poc/evidence/cobc-COACCT01.log` |
| poc-cdrd-date-inquiry | CICS CDRD / CODATE01 (MQ-triggered) | no: NOT MEASURED | CICS (ASKTIME/FORMATTIME); IBM MQ | `modernization/parity/poc/evidence/cobc-CODATE01.log` |

## Rule coverage
Of the 33 approved rules, 33 are **not covered by any measured case** (0 measured cases). The 86 rules still `proposed` are not counted. In phase 6 they get rule-derived unit tests in the migrated code. **Those tests are not parity**: they check the Java against the rule text, not against legacy output.

| Rule | Title | Covering measured case |
|---|---|---|
| BR-COBTUPDT-001 | Action code selects the transaction-type maintenance operation | none measured |
| BR-COBTUPDT-003 | Add creates a new transaction type | none measured |
| BR-COBTUPDT-004 | Update replaces the description of an existing transaction type | none measured |
| BR-COBTUPDT-005 | Delete removes a transaction type | none measured |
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
| BR-COACCT01-005 | Request and reply queue open failures stop the transaction | none measured |
| BR-COACCT01-010 | Invalid-request reply text | none measured |
| BR-COACCT01-017 | Reply put failure: error record and transaction ends | none measured |

## Known gaps
- No measured parity for any part of the scope. The phase 7 parity gate will have 0 cases for `poc-*` and cannot reach the 95% threshold. This is reported in phase 7 as not measured, not as a pass.
- CODATE01's reply is the current system date and time. Even with captures, it would need a pinned clock in the migrated service. That would be a clock-injection design decision, not a normalisation.
- COACCT01 reads ACCTDATA, which stays the legacy system of record. A migrated parity run would need the same ACCTDATA snapshot as the capture.

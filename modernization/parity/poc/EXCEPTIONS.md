# Parity exceptions: scope poc

Functional parity is 44.44% (8 of 18 cases), below the 95% threshold. All 8 measured cases are byte-for-byte equal
(measured parity 100%, record parity 139/139, no normalisations). The 10 cases below fail only because no golden
could be captured off the mainframe; none of them is a known divergence of the migrated code. Each stays open until
a golden is captured on the real platform (z/OS with Db2, CICS and MQ) and the case is re-run.

Owner for every entry: Vinny Thanh, repo owner (to assign a mainframe test slot and an SME).

| Case | Root cause of the missing golden | What the migrated code is checked by meanwhile | Owner |
|---|---|---|---|
| poc-cobtupdt-duplicate-add | The Open-COBOL-ESQL/PostgreSQL emulator returns SQLCODE -403 for a duplicate key, Db2 returns -803; the message text carries the code. The export cites no -803 value, so the migrated code leaves the duplicate SQLCODE open (OQ-COBTUPDT-1) | `MaintenanceRulesTest`, `JdbcTransactionTypeTableTest` | Vinny Thanh, repo owner |
| poc-cobtupdt-update-missing | The emulator returns SQLCODE 0 for an UPDATE that matches no row; Db2 returns +100 | `MaintenanceRulesTest`, `JdbcTransactionTypeTableTest` (zero rows maps to +100) | Vinny Thanh, repo owner |
| poc-cobtupdt-delete-missing | The emulator returns SQLCODE 0 for a DELETE that matches no row; Db2 returns +100 | same as above | Vinny Thanh, repo owner |
| poc-cobtupdt-delete-referenced | The emulator returns SQLCODE -400 for a delete blocked by TRANSACTION_TYPE_CATEGORY rows; Db2 returns -532 (cited) | `JdbcTransactionTypeTableTest` (SQLSTATE 23503 maps to -532) | Vinny Thanh, repo owner |
| poc-cobtupdt-message-remnant | Needs a negative SQLCODE whose message text differs between the emulator and Db2 (-403 versus -803) | `MaintenanceRulesTest` (80-character overlay, BR-COBTUPDT-008) | Vinny Thanh, repo owner |
| poc-cobtupdt-open-failure | INPFILE missing: on GnuCOBOL the program loops forever after 'OPEN FILE NOT OK'; on z/OS the unhandled READ error abends. Neither gives a capturable golden | `TransactionTypeMaintenanceJobTest` | Vinny Thanh, repo owner |
| poc-coacct01-inquiry | Needs a CICS region and an IBM MQ queue manager; the MQ copybooks are not in the export | slice tests in `poc.accountinquiry` (26 rules traced with COACCT01 and CODATE01) | Vinny Thanh, repo owner |
| poc-codate01-date | Same as above | slice tests in `poc.dateinquiry` | Vinny Thanh, repo owner |
| poc-cotrtlic-list-page | Needs a CICS region (BMS map I/O, COMMAREA, SYNCPOINT) with Db2 | slice tests in `poc.typelist` (43 rules traced) | Vinny Thanh, repo owner |
| poc-cotrtupc-update | Same as above | slice tests in `poc.typeupdate` (45 rules traced) | Vinny Thanh, repo owner |

Unit and slice tests are characterisation tests written from the rule catalog and the source, not goldens. They
are not counted as parity.

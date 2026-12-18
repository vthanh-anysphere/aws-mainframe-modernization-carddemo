# Migration notes: scope `poc` (round 6)

Decisions taken before coding (phase 6 prompt step 6), suspected legacy defects that are reproduced rather than
fixed (step 4), and open questions for values the export does not contain (step 5). Every statement cites the
legacy source; nothing here comes from outside the repository.

## Treatments for products below deep kit support

| Product | Programs | Treatment | Evidence |
|---|---|---|---|
| IBM MQ (partial) | COACCT01, CODATE01 | Replace MQOPEN/MQGET/MQPUT/MQCLOSE with a messaging port in the application layer (`receive request`, `send reply`, `send error`) and an adapter per transport. Queue names stay configuration, with the legacy values: reply `CARD.DEMO.REPLY.ACCT` / `CARD.DEMO.REPLY.DATE`, error `CARD.DEMO.ERROR`; the request queue is the trigger message's queue (`MQTM-QNAME`). The 5000 ms get wait interval is configuration. MQ reason and completion codes are **not** invented: the CMQ* copybooks are not in the export, so the adapter reports the transport's own code and the mapping is OQ-6-3. | `app/app-vsam-mq/cbl/COACCT01.cbl:197-198,294,337`, `CODATE01.cbl` same paragraphs |
| CICS (deep for CSD/BMS) | COTRTLIC, COTRTUPC, COACCT01, CODATE01 | Pseudo-conversation becomes a request/response use case with the COMMAREA as an immutable record (reference slice `reference.settlement`); BMS maps become request/response records with the map field names; XCTL to COADM01C becomes a navigation result handled by the facade (scope boundary decision `facade`). | `modernization/scopes/poc/BOUNDARY.md`, `COTRTLIC.cbl:620`, `COTRTUPC.cbl:457` |
| Db2 (embedded SQL) | COBTUPDT, COTRTLIC, COTRTUPC | JDBC adapter per slice; one savepoint per statement so a failing statement leaves the unit of work usable, as Db2 does; commit where the legacy commits (DSN RUN normal end for COBTUPDT; SYNCPOINT or task end for CICS). | `transactiontype/adapter/jdbc/JdbcTransactionTypeStore.java` |
| LE callable services | none in the POC | n/a | `modernization/inventory/FINDINGS.md` Technology profile |
| Assembler | none in the POC | n/a | same |

## Open questions

- **OQ-6-1 SQLSTATE to SQLCODE.** The migrated JDBC adapters map PostgreSQL SQLSTATEs to Db2 SQLCODEs only where
  the legacy source names the SQLCODE: 23505 to -803 (`app/app-authorization-ims-db2-mq/cbl/COPAUS2C.cbl:203`),
  23503 to -532 (`app/app-transaction-type-db2/cbl/COTRTUPC.cbl:1638`), row not found to +100 (`COBTUPDT.cbl:180`).
  Deadlock/timeout (-911, `COTRTUPC.cbl:1561`) needs the SQLSTATE the target database raises for it confirmed by
  the DBA. Any other failure stops the job instead of printing an invented SQLCODE.
- **OQ-6-2 COBTUPDT open failure.** When INPFILE does not open, the legacy program displays `OPEN FILE NOT OK` and
  then reads the unopened file in a loop (BR-COBTUPDT-014, `COBTUPDT.cbl:82-99`). The migrated job writes the same
  line and then stops with an exception instead of looping. This is a deviation that needs a business decision:
  reproduce, or fail the step with a return code chosen by operations.
- **OQ-6-3 MQ codes.** See the MQ row above: the CMQ* copybooks (MQCC-*, MQRC-*) are not in the export.

## Suspected legacy defects, reproduced

| Behaviour | Where | Reproduced in |
|---|---|---|
| Error messages overwrite a shared 80-byte area without clearing it, so a short message after a long one shows the long one's tail (BR-COBTUPDT-011) | `COBTUPDT.cbl:61,123-127,155-161,181` | `transactiontype/domain/MessageArea.java` |
| Return code 4 is never reset, so one bad record marks the whole step (BR-COBTUPDT-012) | `COBTUPDT.cbl:230-233` | `MaintainTransactionTypes.Step.abend` |
| No validation of the type code or description: a one-character code or an empty description is stored (BR-COBTUPDT-005) | `COBTUPDT.cbl:109-129` | `MaintainTransactionTypes.add` |
| Seed description typo `REVERAL` | `ctl/DB2LTTYP.ctl` | data, loaded as is |

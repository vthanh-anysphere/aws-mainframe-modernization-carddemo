# Migration notes

## Shared contracts (scope shared)

- `shared.domain.Account` and `shared.adapter.record.CopybookLayouts.ACCOUNT_RECORD` follow `app/cpy/CVACT01Y.cpy`.
  The copybook's misspelt `ACCT-EXPIRAION-DATE` is kept as the field name so parity field diffs name the legacy field.
- `shared.adapter.record.CopybookLayouts.CARDDEMO_COMMAREA` follows `app/cpy/COCOM01Y.cpy` (160 bytes).
- `shared.domain.TransactionType` is the DCLTRANSACTION-TYPE host structure (`app/app-transaction-type-db2/dcl/DCLTRTYP.dcl`):
  CHAR(2) code kept as received (blanks included), VARCHAR(50) description with trailing spaces kept.
- `shared.adapter.jdbc.JdbcAccountStore` reads the `account` table of `V1__shared_account.sql`. ACCTDATA stays the
  legacy system of record for the poc (SCOPE.md decision), so nothing in the poc writes it.
- Assumption: ASCII with overpunched signs for record files, matching `app/data/ASCII/` (an EBCDIC file transferred as text).

## Pilot: COBTUPDT (scope poc, wave-0) — `poc.maintenance`

Shape copied from `reference.latefee`: file format class (the only one with offsets), use case keeping file order,
domain rules as values (`MessageArea`, `ReturnCode`), job adapter with DD names as arguments.

Reproduced quirks (not fixed):
- BR-COBTUPDT-004/005: descriptions are stored with all 50 characters, trailing spaces included.
- BR-COBTUPDT-008: the 80-byte message area is never cleared; shorter messages keep the tail of earlier ones.
- BR-COBTUPDT-009: type codes are not validated; letters and blanks are inserted as given.
- BR-COBTUPDT-012: an error followed by any SQL statement ends the run with RC 0.

Deviations, each confined to a case the harness cannot measure:
- BR-COBTUPDT-010: a missing INPFILE writes 'OPEN FILE NOT OK' and stops the run with an exception. The legacy job
  loops (GnuCOBOL) or abends (z/OS); neither is a behaviour to copy. Needs an SME decision.
- BR-COBTUPDT-007: only SQLCODEs the export tests are produced: +100 (no row; COBTUPDT.cbl:160) and -532 (delete
  blocked by a RESTRICT foreign key; COTRTUPC.cbl:1638). Any other PostgreSQL error, including a duplicate key,
  stops the run with `UnmappedSqlStateException`.

Open questions:
- OQ-COBTUPDT-1: the Db2 SQLCODE for a duplicate TR_TYPE on insert is not in the export (the rule text's '-803' is
  an example, not a citation). Until the DBA confirms it, a duplicate stops the run instead of logging a code.
- OQ-COBTUPDT-2: INPFILE is a catalogued dataset (`jcl/MNTTRDB2.jcl` `DSN=INPFILE`) with no DCB in the export.
  The harness and the job read 53-byte fixed records after the FD (`RECORDING MODE F`); confirm LRECL/RECFM.
- OQ-COBTUPDT-3: credentials. The job takes a JDBC URL without a password; locally pgjdbc reads `~/.pgpass`, in the
  target platform the connection uses workload identity (Cloud SQL IAM authentication). Confirm with the platform team.

## MQ treatment (COACCT01, CODATE01), decided before coding

- Target: the message boundary becomes ports in the application layer (`RequestQueue`, `ReplyQueue`, `ErrorQueue`);
  the IBM MQ adapter (Jakarta JMS over the IBM MQ client) is deferred until the queue manager and MQSC objects are
  known (FINDINGS.md Technology profile: "ask the MQ admin"). Tests use in-memory adapters.
- Queue names, hard-coded in the legacy programs and kept as configuration: request queue from the trigger message
  (`COACCT01.cbl:191-197`, `CODATE01.cbl:140-146`), replies `CARD.DEMO.REPLY.ACCT` (`COACCT01.cbl:198`) and
  `CARD.DEMO.REPLY.DATE` (`CODATE01.cbl:147`), errors `CARD.DEMO.ERROR` (`COACCT01.cbl:294`, `CODATE01.cbl:243`).
- MQ completion and reason codes are not invented: the MQ copybooks (CMQV, CMQGMOV, ...) are not in the export, so
  reply texts that embed a reason code are an open question.
- LE callable services: none (no CEE* calls). `EXEC CICS ASKTIME`/`FORMATTIME` in CODATE01 (`CODATE01.cbl:343-347`)
  become a `Clock` port in the adapter; the run date never comes from the domain.
- No Assembler programs in this scope.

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
- **OQ-6-4 COBTUPDT read error.** The legacy checks only end of file after each READ; any other read failure
  leaves the previous record in the record area, which is echoed and applied again, possibly forever
  (BR-COBTUPDT-016, `COBTUPDT.cbl:100-108`). The migrated job reads whole 53-byte records and stops with an
  exception on a partial record, before any SQL. Same business decision as OQ-6-2.
- **OQ-6-3 MQ codes.** See the MQ row above: the CMQ* copybooks (MQCC-*, MQRC-*) are not in the export.

## Suspected legacy defects, reproduced

| Behaviour | Where | Reproduced in |
|---|---|---|
| Error messages overwrite a shared 80-byte area without clearing it, so a short message after a long one shows the long one's tail (BR-COBTUPDT-011) | `COBTUPDT.cbl:61,123-127,155-161,181` | `transactiontype/domain/MessageArea.java` |
| Return code 4 is never reset, so one bad record marks the whole step (BR-COBTUPDT-012) | `COBTUPDT.cbl:230-233` | `MaintainTransactionTypes.Step.abend` |
| No validation of the type code or description: a one-character code or an empty description is stored (BR-COBTUPDT-005) | `COBTUPDT.cbl:109-129` | `MaintainTransactionTypes.add` |
| Seed description typo `REVERAL` | `ctl/DB2LTTYP.ctl` | data, loaded as is |

## Slice notes: COACCT01 (`accountinquiry`)

For the coordinator to merge into `migrated/MIGRATION_NOTES.md`. Every line cites the legacy source
(`app/app-vsam-mq/cbl/COACCT01.cbl`, physical lines). Rules: `modernization/rules/programs/COACCT01.json` (22 approved).

### Treatments

| Legacy | Treatment | Where |
|---|---|---|
| MQOPEN/MQGET/MQPUT/MQCLOSE + EXEC CICS SYNCPOINT (`COACCT01.cbl:222-322,325-387,462-499,501-537,552-619`) | Port `AcctInquiryMessaging` (open error/request/reply queue, `receiveRequest(wait)`, `sendReply`, `sendError`, `commit`, three closes). Each call returns `AcctInquiryMqStatus(completedOk, conditionCode, reasonCode)` with the **transport's own** codes; the slice never asserts an MQ value (OQ-6-3). "No message available" is the adapter's flag on the receipt, tested whatever the completion code (`:377`). Test adapter `InMemoryAcctInquiryMessaging` keeps the unit of work (puts pending until `commit`) and uses its own codes (`OK` = 0/0, `EMPTY` = 1/1). No production MQ adapter yet. | `application/AcctInquiryMessaging.java`, `adapter/memory/InMemoryAcctInquiryMessaging.java` |
| Queue names and wait (`:198`, `:294`, `:337`) | `AcctInquirySettings(replyQueueName, errorQueueName, waitIntervalMillis, terminationRestartLimit)`; `legacy()` = `CARD.DEMO.REPLY.ACCT`, `CARD.DEMO.ERROR`, 5000 ms, 100. Request queue = trigger's `MQTM-QNAME`. | `application/AcctInquirySettings.java` |
| EXEC CICS RETRIEVE INTO(MQTM) (`:191-196`) | The CICS facade performs the RETRIEVE and passes `AcctInquiryTrigger` (queue name, or RESP/RESP2) to `AcctInquiryService.run`. The observable order is kept: the error queue is opened before the trigger is used. | `application/AcctInquiryTrigger.java` |
| EXEC CICS READ DATASET('ACCTDAT') (`:394-402`) | Shared port `AcctDataStore.findAccount(long)` (empty = NOTFND). A store that knows RESP/RESP2 throws `AcctInquiryFileResponseException(resp, resp2)`; the shared `JdbcAcctDataStore` throws a plain `IllegalStateException` (OQ-6-3-AcctInquiry). | `AcctInquiryService.processRequestReply` |
| DISPLAY MQ-ERR-DISPLAY (`:320`, `:532`) | Port `AcctInquiryConsole.record(line)`; adapter `LoggingAcctInquiryConsole` logs it at error level (queue names and codes only, no account data). | `adapter/logging/LoggingAcctInquiryConsole.java` |
| WS-ACCT-RESPONSE (`:130-169`), MQ-ERR-DISPLAY (`:58-67`) | `RecordLayout`s of 252 and 113 bytes; amounts S9(10)V99 zoned with trailing overpunch, ISO-8859-1 single-byte text (the ASCII convention of `modernization/data/shared/DATA_MAPPING.md`, Conversion). The host code page is readiness OQ-0-1. | `domain/AcctInquiryReply.java`, `domain/AcctInquiryErrorRecord.java` |
| WORKING-STORAGE of one run (IS INITIAL, `:2`) | Immutable `Run` record threaded through the use case (error display, MQ-BUFFER, descriptor ids, the three open flags, counter); a fresh one per `run`. | `AcctInquiryService.Run` |
| Spring wiring | None: plain classes wired in tests. No bean starts at boot. | n/a |

### Open questions

- **OQ-6-1-AcctInquiry Non-numeric account number.** WS-KEY is PIC 9(11) filled from raw message bytes (`:110-111,373`) and tested with `WS-KEY > ZEROES` (`:393`) without a numeric check; the result for spaces or letters depends on the compiler (BR-COACCT01-010 open question). The migrated code treats any key that is not 11 digits 0-9 as "not greater than zero": no file read, and the invalid-request reply with the raw key and function. This needs a parity probe on the legacy runtime.
- **OQ-6-2-AcctInquiry Initial receive buffer.** MQ-BUFFER has no VALUE clause (`:50`), so the bytes a first short request is completed from (BR-COACCT01-009) are undefined. The migrated run starts from 1,000 spaces.
- **OQ-6-3-AcctInquiry Store failure codes.** On WHEN OTHER the legacy moves WS-RESP-CD/WS-REAS-CD into the error record (`:439-440`). The shared `AcctDataStore` has no way to report CICS RESP/RESP2, and `JdbcAcctDataStore` throws `IllegalStateException` without codes. The migrated code then leaves the two code fields as the last queue operation set them rather than invent CICS values. (Checkstyle `IllegalCatch` also means only `IllegalStateException` is caught; other runtime failures propagate.) Proposed kit change: give the shared port a typed failure that carries the response codes.
- **OQ-6-4-AcctInquiry Shutdown recursion (deviation).** A close failure performs 8000-TERMINATION again with the open flags still set (`:572,594,617-618`); the legacy has no limit. The migrated shutdown restarts from the first close at most `terminationRestartLimit` times (legacy settings: 100), then throws `IllegalStateException`. Needs a business decision (BR-COACCT01-020 open question).
- **OQ-6-5-AcctInquiry Message counter start.** MQ-MSG-COUNT PIC 9(09) has no VALUE (`:54`), and `ADD 1` (`:375`) works on undefined storage. The migrated counter starts at 0, wraps at 9 digits, and is only returned in `AcctInquiryRunResult` for tests.
- **OQ-6-6-AcctInquiry Descriptor ids and other descriptor fields.** MQMI-NONE/MQCI-NONE (`:344-345`) and the initial CMQMDV ids are not in the export; `AcctInquiryMessageIds.NONE` stands for them and the adapter maps it. After a failed MQGET the ids are taken to stay NONE. BR-COACCT01-016 says every other descriptor field of the reply is inherited from the request. The port carries only the ids, so a production adapter must reuse the request descriptor.
- **OQ-6-7-AcctInquiry Unit of work at task end.** On error paths, puts made since the last SYNCPOINT are left to CICS task-end processing (BR-COACCT01-006/015/017/019 open questions). The in-memory adapter leaves them pending (`errorRecords()` lists both pending and delivered). A production adapter needs the business answer.

### Suspected legacy defects, reproduced

| Behaviour | Where (legacy) | Reproduced in |
|---|---|---|
| RESP2 moved onto itself, so the trigger error always shows `00000000` for it; RESP1 unsigned; step spelt `CICS RETREIVE` (BR-COACCT01-002) | `COACCT01.cbl:200-205` | `AcctInquiryErrorRecord.withTriggerFailure` |
| File error text cut to `ERROR WHILE READING ACCTF`; queue-name field holds the request queue, not the file (BR-COACCT01-015) | `:441-443` | `AcctInquiryErrorRecord.withFileReadFailure` |
| Completion/reason codes (signed binary) kept as 2 and 5 unsigned low-order digits (BR-COACCT01-019) | `:62-64` | `AcctInquiryErrorRecord.withCodes` |
| Error fields not cleared between steps; stale ids on error messages (BR-COACCT01-019) | `:185,504-521` | `AcctInquiryService.reportError` |
| Reply-queue close failure records the request queue name (BR-COACCT01-020); not observable, because every later report overwrites the field | `:592` | `AcctInquiryService.closePass` |
| Request/reply close failures never reported; error-queue close failure reported on the queue that failed to close; shutdown restarts (BR-COACCT01-020) | `:572,594,610-618` | `AcctInquiryService.closePass` / `terminate` |
| Open flags named crosswise (REPLY-QUEUE-OPEN for the request queue), used consistently (BR-COACCT01-005) | `:245,279,540-545` | `AcctInquiryService.Run` (named by meaning, noted) |
| Received length ignored and buffer not cleared: a short request takes bytes of the previous reply (BR-COACCT01-009) | `:369,373,467` | `AcctInquiryReceiveBuffer.receive` / `hold` |
| Requester's reply-to queue saved but ignored (BR-COACCT01-003) | `:366,371` | `AcctInquiryService.getRequest` |
| Reply message id = request message id, correlation id = request correlation id (BR-COACCT01-016) | `:469-470` | `AcctInquiryService.putReply` |
| No space before `FUNCTION : ` in the invalid-request reply (BR-COACCT01-010) | `:450-451` | `AcctInquiryReply.invalidRequest` |
| Not found uses the same `INVALID REQUEST PARAMETERS` wording (BR-COACCT01-014) | `:428-435` | `AcctInquiryReply.notFound` |
| Amounts sent as zoned overpunch, no decimal point (BR-COACCT01-013) | `:140-167` | `AcctInquiryReply.found` |
| Unused, uninitialised message counter (BR-COACCT01-021) | `:54,375` | `AcctInquiryService.Run.counted` |

## Slice notes: CODATE01 (`dateinquiry`)

Slice `com.carddemo.modernization.dateinquiry`, prefix `DateInquiry`. Legacy: `app/app-vsam-mq/cbl/CODATE01.cbl`.
Rules BR-CODATE01-001 to 017, all cited in `src/main` and `src/test`.

### Treatments

| Legacy | Migrated | Evidence |
|---|---|---|
| MQOPEN / MQGET / MQPUT / MQCLOSE | Port `application.DateInquiryQueues` (`openForInput`, `openForOutput`, `receive`, `sendReply`, `sendError`, `close`), named queues. Test/demo adapter `adapter.mq.DateInquiryInMemoryMq` holds gets and puts until commit (SYNCPOINT options). No production MQ client adapter: the pom has no MQ client dependency (see OQ-6-1-DateInquiry). | `CODATE01.cbl:171-236, 283-309, 366-390, 405-427, 456-523` |
| Hardcoded `CARD.DEMO.REPLY.DATE`, `CARD.DEMO.ERROR`, 5000 ms wait | `application.DateInquirySettings` (configuration, `legacy(timeSeparator)` gives the legacy values); request queue from the trigger | `CODATE01.cbl:147, 243, 285-286` |
| EXEC CICS RETRIEVE INTO(MQTM) | Port `DateInquiryTrigger`; facade `adapter.cics.DateInquiryStartTrigger` holds the trigger data the run is started with (RESP/RESP2 as the runtime reports them, no CICS values assumed) | `CODATE01.cbl:140-159` |
| EXEC CICS ASKTIME + FORMATTIME | Clock port `DateInquiryClock.askTime()` (LocalDateTime), read once per request; adapter `adapter.clock.DateInquirySystemClock(ZoneId)`. Formatting in `domain.DateInquiryReplyText` (MM-DD-YYYY, time with a configured separator). `shared.domain.ScreenDateTime` not used: it is MM/DD/YY (CSDAT01Y), CODATE01 is MM-DD-YYYY. | `CODATE01.cbl:343-353` |
| EXEC CICS SYNCPOINT | Port `DateInquiryUnitOfWork.commit()` | `CODATE01.cbl:275-277` |
| DISPLAY MQ-ERR-DISPLAY | Port `DateInquiryConsole.show`; adapter `adapter.log.DateInquiryLogConsole` (System.Logger, ERROR level) | `CODATE01.cbl:269, 438` |
| MQ-ERR-DISPLAY (113 bytes) | `domain.DateInquiryErrorRecord` over a `RecordLayout`; codes moved through `PicNumber` 9(02)/9(05) | `CODATE01.cbl:58-67` |
| MQ-MESSAGE-DESCRIPTOR shared by all calls | `application.DateInquiryEnvelope` carried in the run state: ids set to "none" before each get, request's ids on success, reused by the reply and by any later error put | `CODATE01.cbl:292-293, 313-321, 377-378` |
| WORKING-STORAGE, PROGRAM IS INITIAL | `application.DateInquiryRunState` record, fresh per `run()` | `CODATE01.cbl:2` |
| Spring wiring | None added. The use case and adapters are plain classes wired by the caller (tests); no bean starts at boot. | - |

### Suspected legacy defects, reproduced

| Behaviour | Rule | Where | Reproduced in |
|---|---|---|---|
| RESP2 moved onto itself, so the trigger-failure text always shows `00000000` for it; RESP shown unsigned | BR-CODATE01-002 | `CODATE01.cbl:150-151` | `DateInquiryErrorRecord.triggerFailed` |
| Completion/reason codes (S9(9) binary) kept as low-order 2/5 unsigned digits | BR-CODATE01-015 | `CODATE01.cbl:63-65` and every `MOVE MQ-CONDITION-CODE` | `DateInquiryErrorRecord.withCodes` |
| Error record fields not set by the failing step keep stale values (codes of the last call, queue name, step text); error messages carry the last descriptor ids | BR-CODATE01-015 | `CODATE01.cbl:134, 405-441` | `DateInquiryRunState`, `DateInquiryTransaction.sendError` |
| Request's reply-to queue saved but ignored; replies always to the fixed queue | BR-CODATE01-003 | `CODATE01.cbl:315, 320, 147` | `DateInquiryTransaction.processRequestReply` |
| Reply reuses the request's message id and correlation id (not correlation = request msg id) | BR-CODATE01-012 | `CODATE01.cbl:377-378` | same |
| Request content never examined | BR-CODATE01-009 | `CODATE01.cbl:322-323` | same (payload ignored) |
| Close failure re-performs 8000-TERMINATION with open flags still set: shutdown restarts from the request queue, already-closed queues are closed again; repeats while a close fails (unbounded) | BR-CODATE01-016 | `CODATE01.cbl:442-454, 476, 498, 521-522` | `DateInquiryTransaction.terminate` |
| Reply-queue close failure records the request queue name | BR-CODATE01-016 | `CODATE01.cbl:496` | same |
| Request/reply close failures not reported; error-queue close failure reported on the error queue | BR-CODATE01-016 | `CODATE01.cbl:472-476, 494-498, 517-522` | same |
| Open flags crossed (request open sets REPLY-QUEUE-OPEN, reply open sets RESP-QUEUE-OPEN), used consistently | BR-CODATE01-005 | `CODATE01.cbl:194, 228, 444-449` | `DateInquiryRunState` (flags named by the queue they track) |
| "No message" tested on the reason code only after a not-OK completion; any other not-OK read is fatal | BR-CODATE01-006/008 | `CODATE01.cbl:312-336` | `DateInquiryTransaction.getRequest` |

### Deviations

- **MQ-MSG-COUNT start value** (BR-CODATE01-017, `CODATE01.cbl:54`): no VALUE clause, so the legacy starts from undefined storage. The migrated count starts at 0 (PIC 9(09), wraps at 10^9) and is returned in `DateInquiryRun`; nothing reads it, as in the legacy.

### Open questions

- **OQ-6-1-DateInquiry Production MQ adapter.** Only the in-memory transport exists. A production adapter needs the site's MQ client library (not in the pom) and must map its completion/reason codes to `DateInquiryQueueResult` without inventing values (OQ-6-3): `ok` = MQCC-OK, `noMessageAvailable` = MQRC-NO-MSG-AVAILABLE. Also confirm whether a failed get changes the descriptor ids (the port lets the adapter return what it left). `CODATE01.cbl:292-293, 301-309`.
- **OQ-6-2-DateInquiry Time separator.** FORMATTIME `TIMESEP` with no argument uses the CICS default character (`CODATE01.cbl:351-352`); the export does not state it. `DateInquirySettings.timeSeparator` has no default; tests use `':'`, the only explicit separator in the legacy tree (`app/cbl/COBIL00C.cbl:260`). SME to confirm (open question on BR-CODATE01-010).
- **OQ-6-3-DateInquiry Business time zone.** `DateInquirySystemClock` takes the zone as configuration; which zone the CICS region uses is not in the export (BR-CODATE01-010, `CODATE01.cbl:343-345`).
- **OQ-6-4-DateInquiry Unbounded shutdown restart.** A close that keeps failing makes the legacy re-perform 8000-TERMINATION indefinitely (or until the runtime stops it); the migrated loop also repeats without a bound. Business decision needed before production (BR-CODATE01-016, `CODATE01.cbl:476, 498, 521-522`).
- **OQ-6-5-DateInquiry Uncommitted work at run end.** Error paths end without SYNCPOINT; the unit of work outcome is left to the runtime (`DateInquiryUnitOfWork` has no rollback; the in-memory adapter leaves it pending). Confirm the intended outcome (BR-CODATE01-006/013/015, `CODATE01.cbl:453`).

## Slice notes: COTRTUPC (`transactiontypeupdate`)

Slice: `com.carddemo.modernization.transactiontypeupdate` (prefix `TypeUpdate`), 32 main source files, 8 test source files.
Legacy: app/app-transaction-type-db2/cbl/COTRTUPC.cbl, map app/app-transaction-type-db2/bms/COTRTUP.bms
(copybook app/app-transaction-type-db2/cpy-bms/COTRTUP.cpy). Rules: modernization/rules/programs/COTRTUPC.json,
BR-COTRTUPC-001..046, all 46 cited in `src/main` (`@BusinessRule`) and in `src/test`.

Build: `mvn -q -B -f /tmp/r6-gen/upc/migrated/pom.xml verify` exit 0, 149 tests, 0 failures, 0 errors, 0 skipped
(61 of them in this slice).

### Treatments

| Legacy | Target |
|---|---|
| Pseudo-conversational program, one task per key press (COTRTUPC.cbl:345-571) | `application.TypeUpdateTransaction.handle(TypeUpdateRequest)`: one call per key press, replays 0000-MAIN in the legacy order |
| Input: EIBAID, RECEIVE MAP CTRTUPA (TRTYPCDI X(2), TRTYDSCI X(50)), DFHCOMMAREA | `TypeUpdateRequest` (key, the two fields as RECEIVE MAP leaves them, LOW-VALUES when not sent; `Optional` CARDDEMO-COMMAREA and program area; EIBCALEN = 0 is both empty) |
| COMMAREA = CARDDEMO-COMMAREA (160) + WS-THIS-PROGCOMMAREA (105) (COTRTUPC.cbl:294-335) | shared `CardDemoCommarea` + immutable record `domain.TypeUpdateCommarea` (change action, old/new type and description, widths enforced) |
| TTUP-CHANGE-ACTION 88-levels (COTRTUPC.cbl:296-327) | `domain.TypeUpdateState` (code = the byte SET stores; SPACES also reads as not fetched); declared transitions in `domain.TypeUpdateMachine`; statechart modernization/statecharts/cotrtupc.md |
| SEND MAP ... ERASE CURSOR, RETURN TRANSID('CTTU') COMMAREA (COTRTUPC.cbl:559-571, 1425-1443) | `TypeUpdateResult.Shown(screen, commarea, programArea)`; `domain.TypeUpdateScreen` holds every output field with explicit enums for attributes (`TypeUpdateAttribute`, by DFHBMSCA name), colours (`TypeUpdateColor`) and the cursor field (`TypeUpdateField`) |
| XCTL to the caller / COADM01C after SYNCPOINT (COTRTUPC.cbl:429-460) | `TypeUpdateResult.Transferred(program, commarea)`: a navigation value; the caller's router (scope boundary `facade` for COADM01C) acts on it |
| HANDLE ABEND / ABEND-ROUTINE / ABEND ABCODE('9999') (COTRTUPC.cbl:348-350, 1073-1080, 1675-1698) | `TypeUpdateResult.Abended(AbendData)`; the CICS facade backs the unit of work out |
| WS-MISC-STORAGE flags and WS-RETURN-MSG X(75) | `domain.TypeUpdateWork`, a value passed from step to step (each paragraph returns a new one) |
| Embedded SQL on CARDDEMO.TRANSACTION_TYPE, EXEC CICS SYNCPOINT | port `application.TypeUpdateStore` (`find`, `saveDescription`, `saveNew`, `purge`, `commit`); adapter `adapter.jdbc.JdbcTypeUpdateStore` (DriverManager, autocommit off, one savepoint per statement, rollback to it on failure) |
| CICS task boundary (normal end = syncpoint, abend = backout) | `adapter.cics.TypeUpdateCicsFacade.task(request)` with `TypeUpdateUnitOfWork` (store + `backout` + `close`) |
| FUNCTION CURRENT-DATE (COTRTUPC.cbl:1113-1124) | port `TypeUpdateClock`, adapter `TypeUpdateSystemClock(java.time.Clock)`; domain gets `ScreenDateTime` |
| SQLCODE / SQLERRM / WS-DISP-SQLCODE PIC ----9 | `domain.TypeUpdateSqlResult` (SQLCODE, or the SQLSTATE when COTRTUPC names no SQLCODE for it; `sqlerrm()` = 2-character SQLERRML + SQLERRMC X(70); `display()` via `EditedPicture.of("----9")`) |

SQLSTATE mapping (`JdbcTypeUpdateStore.db2Sqlcode`): 23503 -> -532 (COTRTUPC.cbl:1638); a SELECT without a row -> +100;
an UPDATE or DELETE touching no row -> +100. 23505 is not mapped (COTRTUPC never tests -803); deadlock / lock
timeout (-911, COTRTUPC.cbl:1561) is not mapped (OQ-6-1 in MIGRATION_NOTES, OQ-6-1-TypeUpdate below). A failure
without a mapped SQLCODE ends the task abnormally for SELECT, UPDATE and DELETE (the program branches on the code);
for the INSERT, whose outcome COTRTUPC only tests for zero (COTRTUPC.cbl:1603-1607), it takes the WHEN OTHER branch
as the legacy does.

Spring configuration: none added. The slice has no beans; nothing starts at boot.

Verified by hand against PostgreSQL 16 (scratch database `upc_scratch`, migrations V1 and V2, outside the repo):
lookup, -532 refusal with the PostgreSQL message (the unit of work stays usable after the failed DELETE), update,
update-then-insert of a new code (stored padded to 50), delete.

### Reproduced legacy defects (behaviour kept, test named)

| Rule | Legacy | What the target does | Test |
|---|---|---|---|
| BR-COTRTUPC-003 | COTRTUPC.cbl:366-380 | first-entry test runs before the COMMAREA is loaded; an XCTL arrival copies 105 bytes from beyond the caller's 160 (modelled as an initialised program area, OQ-6-4-TypeUpdate) | `TypeUpdateTransactionTest.arrivalFromMenuOrListStartsFresh` |
| BR-COTRTUPC-007 | COTRTUPC.cbl:448 | F3 forces user type 'A', whatever the caller's user type | `exitReturnsToCallerAsAdmin` |
| BR-COTRTUPC-007, 040 | COTRTUPC.cbl:450 | LIT-THISMAPSET 'COTRTUP ' (8) moved to CDEMO-LAST-MAPSET X(7) | `exitWithoutCallerGoesToAdminMenu` |
| BR-COTRTUPC-010 | COTRTUPC.cbl:835-837, 934-966 | '-5', '+5', '5.' looked up as '05'; '.5' passes 'not zero' and is looked up as '00' | `numericTestAcceptsSignsAndPoints`, `TypeUpdateEditsPropertyTest.signedFormsStoreWholePart` |
| BR-COTRTUPC-013 | COTRTUPC.cbl:1221-1225 | details screen shows the search prompt | `foundCodeShowsDetails` |
| BR-COTRTUPC-015 | COTRTUPC.cbl:994-996, 1497-1506 | a lookup error goes to the not-found / add screen | `lookupErrorOffersAdd` |
| BR-COTRTUPC-016 | COTRTUPC.cbl:657-670, 700-706 | a new code on the not-found screen skips the code edits ('5' looked up as '5 ', 'AB' as typed) | `newCodeOnNotFoundBypassesEdits` |
| BR-COTRTUPC-020 | COTRTUPC.cbl:783-812 | no-change test ignores case and surrounding spaces | `noChangeIgnoresCaseAndSpaces`, `TypeUpdateEditsPropertyTest.caseAndSpacesAreNoChange` |
| BR-COTRTUPC-023 | COTRTUPC.cbl:1531-1595 | no re-read or lock: last writer wins; add over an existing row updates it; a deleted row is re-created | `lastWriterWins` |
| BR-COTRTUPC-024 | COTRTUPC.cbl:1539-1542 | description written with length 50 (padded) | `saveUpdatesAndCommits`, `TypeUpdateStatefulPropertyTest.savedDescriptionsAreFiftyLong` |
| BR-COTRTUPC-026 | COTRTUPC.cbl:1566-1576, 1583-1588 | update/insert error text overwrites 'Update of record failed', state becomes C ('Changes committed to database'), F never reached | `failedUpdateReportedAsCommitted`, `failedInsertShowsUpdateSqlcode` |
| BR-COTRTUPC-027 | COTRTUPC.cbl:1607-1616 | insert error shows the update's SQLCODE (100) | `failedInsertShowsUpdateSqlcode` |
| BR-COTRTUPC-032 | COTRTUPC.cbl:1638-1648 | -532 message duplicates SQLERRM (second copy never fits); state stays 8 | `deleteRefusedByChildren` |
| BR-COTRTUPC-034 | COTRTUPC.cbl:1073-1080 | F5 in 9, Enter/F5 in 8 abend 'UNEXPECTED DATA SCENARIO' 9999 ('0001' overwritten, COTRTUPC.cbl:1682) | `unexpectedStateAbends` |
| BR-COTRTUPC-035 | COTRTUPC.cbl:1677-1678, app/cpy/CSMSG02Y.cpy (ABEND-MSG VALUE SPACES) | the LOW-VALUES test never holds, so a system abend sends a blank message, never 'UNEXPECTED ABEND OCCURRED.' (OQ-6-8-TypeUpdate) | `storeFailureAbends` |
| BR-COTRTUPC-039 | COTRTUPC.cbl:729-730, 1053-1055, 1065-1072, 1177-1178 | state K overwritten at once, unreachable branches kept as code (`decideAction`), unused messages kept as constants | `codeEdits`, `messageTexts`, `TypeUpdateMachineTest.statechartStates` |

### Open questions

| Id | Legacy | Question | Target now |
|---|---|---|---|
| OQ-6-1-TypeUpdate | COTRTUPC.cbl:1561 | Which PostgreSQL SQLSTATEs stand for Db2 -911 (40P01 deadlock, 55P03 lock not available, 57014 lock_timeout cancel)? Same as MIGRATION_NOTES OQ-6-1. | not mapped: the save abends instead of showing 'Could not lock record for update'; the lock path is tested with a scripted -911 only |
| OQ-6-2-TypeUpdate | COTRTUPC.cbl:1497-1506, 1566-1576, 1650-1660 | Any other negative SQLCODE (read error, update error, other delete error) has no PostgreSQL SQLSTATE mapping. Should the target show the PostgreSQL SQLSTATE in place of the SQLCODE, or keep abending? | abend 9999 with a blank message; message paths tested with scripted SQLCODEs |
| OQ-6-3-TypeUpdate | COTRTUPC.cbl:1504, 1574, 1614, 1645-1646, 1658 | SQLERRM is shown raw: SQLERRML as 2 binary bytes, then SQLERRMC. PostgreSQL message texts differ from Db2's tokens. Is the PostgreSQL first message line acceptable, and how should the presentation adapter show the two length bytes? | first line of the driver message; the two bytes kept as characters U+0000 and U+00nn |
| OQ-6-4-TypeUpdate | COTRTUPC.cbl:376-380 | On XCTL arrival (160-byte COMMAREA) the program copies 105 bytes from beyond the caller's area. What do they hold on the real region? | initial program area (spaces); the fresh-start branch clears it before use (BR-COTRTUPC-003) |
| OQ-6-5-TypeUpdate | COTRTUPC.cbl:1269-1423 (DFHBMSCA constants) | The attribute byte values of DFHBMPRF, DFHBMFSE, DFHBMASB, DFHBMDAR and DFHRED are not in the repository (DFHBMSCA is an IBM copybook). | enums by constant name; the presentation adapter maps them |
| OQ-6-6-TypeUpdate | COTRTUPC.cbl:657-670, 1475-1482 | A code partly made of LOW-VALUES (typed then erased with EOF) reaches the SELECT on the not-found path (BR-COTRTUPC-016). Db2 returns +100; PostgreSQL rejects U+0000 in text. | the SELECT fails without an SQLCODE: abend |
| OQ-6-7-TypeUpdate | COTRTUPC.cbl:348-350 | HANDLE ABEND catches every abend. Checkstyle `IllegalCatch` forbids catching RuntimeException in main code, so only store failures and the unexpected-state abend reach ABEND-ROUTINE; a programming error propagates to the caller. Accept? | as described |
| OQ-6-8-TypeUpdate | COTRTUPC.cbl:1677-1678, app/cpy/CSMSG02Y.cpy | BR-COTRTUPC-035 says 'UNEXPECTED ABEND OCCURRED.' is sent when no message was set, but ABEND-MSG has VALUE SPACES and the test is for LOW-VALUES, so the default never shows. Confirm the rule wording. | blank message (as the code behaves) |
| OQ-6-9-TypeUpdate | COTRTUPC.cbl:1113-1124 | FUNCTION CURRENT-DATE gives the region's local time. Which zone does the target run in? | the facade's `Clock` decides (adapter configuration) |

### Process notes

- No guard-hook blocks.
- Full build first failed in the seeded reference slice, not in this one: `LateFeePropertyTest.feeIsMonotonicInTheBalance`
  (migrated/src/test/java/com/carddemo/modernization/reference/latefee/domain/LateFeePropertyTest.java:33-44, generator
  :46-50) found balance 6,682,372.96 -> fee 250.00 above 5,354,062.28 -> 235.59, because
  `LateFeeCalculator.java:38` stores balance x rate into `PIC S9(5)V99` and truncates the high-order digits
  (100,235.59 -> 235.59). The property is false for balances above about 6.67 million; it fails on some random seeds
  and jqwik then replays the saved sample from `.jqwik-database` (gitignored) on every later run. I removed that
  cache file and re-ran; I did not edit the reference slice. Seeded from
  /tmp/kit-df85aef/templates/target-project/src/test/java/com/example/modernization/reference/latefee/domain/LateFeePropertyTest.java:33-49.
- SpotBugs EI_EXPOSE_REP2 fired on `TypeUpdateTransaction(TypeUpdateStore, ...)` because the port had a method
  `erase`, which SpotBugs 4.8.6 treats as setter-like (its prefixes: set, put, add, insert, delete, remove, erase, clear,
  push, pop, enqueue, dequeue, write, append, replace, load, apply). /tmp/r6-gen/BRIEF.md:29 recommends `erase`. Renamed
  to `purge`.

## Slice notes: COTRTLIC (`transactiontypelist`)

Package `com.carddemo.modernization.transactiontypelist`, class prefix `TypeList`. Legacy:
`app/app-transaction-type-db2/cbl/COTRTLIC.cbl` (line numbers below are physical lines of that file),
map `app/app-transaction-type-db2/bms/COTRTLI.bms`, copybooks `CSDB2RPY.cpy`, `CSDB2RWY.cpy`, `DCLTRTYP.dcl`.
Rules: `modernization/rules/programs/COTRTLIC.json`, BR-COTRTLIC-001..034, all 34 cited in `src/main` and `src/test`.
Build: `mvn -q -B -f /tmp/r6-gen/lic/migrated/pom.xml verify` passes, 167 tests in the project (74 JUnit tests and 5 jqwik properties in this package).

### Treatments

- **Request/response use case.** `application.TypeListInteraction.handle(TypeListRequest)` is one pseudo-conversational
  task in the order of 0000-MAIN (498-915). The request is the key pressed (`TypeListKey`), the common area
  (`shared.domain.CardDemoCommarea`, empty = EIBCALEN 0), the program area (`domain.TypeListCommarea`, an immutable
  record of WS-THIS-PROGCOMMAREA 377-418), the map input (`domain.TypeListMapInput`) and the clock value. The reply
  (`application.TypeListReply`) is one of SEND_MAP (screen + stamped common area + program area + next TRANSID CTLI,
  COMMON-RETURN 899-915), TRANSFER (XCTL target program + 160-byte common area only, 620-623, 648-651) or SEND_TEXT
  (WS-LONG-MSG, conversation ends, 2089-2099). Nothing is kept between calls.
- **Map output.** `domain.TypeListScreen` holds every field the program writes, each a `TypeListMapField` with value,
  attribute (`TypeListAttribute`: DFHBMPRO, DFHBMPRF, DFHBMFSE, DFHBMASF or map default), colour (`TypeListColor`: RED,
  NEUTRAL, BLUE, DFHBMDAR, map default) and the cursor request (MOVE -1 TO ...L). `cursorField()` resolves the BMS
  symbolic cursor (OQ-6-6-TypeList).
- **Flags.** COBOL 88-levels on LOW-VALUES that INITIALIZE turns into spaces are three-state (`TypeListFlag`
  LOW_VALUES / SPACES / YES). This matters: after INITIALIZE WS-MISC-STORAGE (500) the "changed" flags are spaces, so
  neither their NO nor YES 88 is true; the PF10 confirmation (666-678) needs NO = LOW-VALUES.
- **Numeric pictures.** Page number PIC 9(1) via `PicNumber` with truncation (`TypeListPageNumber`); SQLCODE display
  PIC ----9 via `EditedPicture` (`TypeListMessageArea.sqlcodeText`).
- **Messages.** All literals byte for byte in `domain.TypeListLiterals`. 9999-FORMAT-DB2-MESSAGE keeps the STRING into
  a not-cleared 800-byte area and the MOVE to the 75-byte WS-RETURN-MSG (`TypeListMessageArea.db2`). First-wins
  (IF WS-RETURN-MSG-OFF) and last-wins (MOVE) sets are kept per statement.
- **SQL.** Port `application.TypeListStore` (one method per legacy statement, returns the SQLCODE the program tests),
  JDBC adapter `adapter.jdbc.JdbcTypeListStore` (DriverManager, one connection per task, autocommit off, one savepoint
  per statement, rolled back to on failure). SQL keeps the legacy predicates and order: forward cursor
  `tr_type >= :start ... ORDER BY tr_type`, backward `< :start ... DESC`, the flag-guarded filter predicates, COUNT(1),
  UPDATE and DELETE by key, priming query `SELECT 1`. SQLSTATE mapping only for codes the legacy names: 23503 -> -532
  (1918); zero rows on UPDATE/DELETE -> +100. Everything else (including deadlock, -911 at 1874) throws
  `TypeListDatabaseException`; the -911 and generic branches are reproduced in the use case and exercised with a fake
  store. Checked manually against the local PostgreSQL 16 with the V2 schema: ordering, filters, LIKE without escape,
  -532 on a referenced type with the transaction still usable after the savepoint rollback, +100 on missing rows.
- **Unit of work.** `adapter.cics.TypeListCicsFacade` (plain class, no Spring bean): opens a `TypeListUnitOfWork`,
  runs the task, commits at the end of a normal task (RETURN/XCTL), rolls back when the task fails (abend back-out),
  closes always. EXEC CICS SYNCPOINT inside the program is `TypeListStore.syncpoint()` (commit).
- **Configuration candidates (BR-029..034)** are kept as named constants with the legacy values
  (`TypeListCommarea.PAGE_SIZE`, `TypeListInputEdits.DELETE_CODE/UPDATE_CODE`, `TypeListLiterals`, the SQL table
  name, `TypeListRow.DESCRIPTION_LENGTH`), not externalised: the rules are marked "candidate" and no approved
  configuration source exists for online programs yet.

### Reproduced defects (legacy behaviour kept, tests pin it)

| Rule | Legacy | Behaviour reproduced | Where in Java |
|---|---|---|---|
| BR-COTRTLIC-009 | COTRTLIC.cbl:991 vs 1136, 1174 | 1210-EDIT-ARRAY tests the filter-changed flags before 1220/1230 set them, so a filter change never clears the row selections; a D left on a row then acts on whatever row is at that position on the new page 1 | `TypeListInputEdits.editArray`; test `TypeListInteractionTest.Filters.filterChangeKeepsSelection` |
| BR-COTRTLIC-018 | 666-678, 1397, 1915 | PF10 is accepted when either pending flag is set and the selected row number is unchanged; the pending action is not compared with the code now typed, so a pending delete lets PF10 save an update with no update prompt | `TypeListInteraction.confirmation`; test `Update.pendingFlagBypassesConfirmation` |
| BR-COTRTLIC-021 | 770, 403 | ADD 1 to PIC 9(1) 9 gives 0; 8000-READ-FORWARD then makes 0 into 1 (1646-1648), so the page after 9 shows "1" | `TypeListPageNumber.next`, `TypeListPageReads.readForward`; test `Paging.pageNumberWraps` |
| BR-COTRTLIC-020 | 784 | SUBTRACT 1 from unsigned PIC 9(1) 0 leaves 1 | `TypeListPageNumber.previous`; property `pageNumberIsOneDigit` |
| BR-COTRTLIC-020 | 1746-1790 | a previous page with fewer than 7 rows ends with +100, reported as 'Error on fetch Cursor C-TR-TYPE-BACKWARD SQLCODE:  100'; the open's result is not checked before fetching | `TypeListPageReads.readBackward`; test `Paging.shortPreviousPage` |
| BR-COTRTLIC-020/024 | 1532-1535 after 784 | paging back successfully onto page 1 shows 'No previous pages to display' (CA-FIRST-PAGE is tested after the SUBTRACT) | `TypeListScreenBuilder.message`; test `Paging.pageUp` |
| BR-COTRTLIC-008 | 1251-1266 vs 1826-1835 | a failed count leaves WS-RECORDS-COUNT 0, so its database message is overwritten by 'No Records found for these filter conditions' | `TypeListInputEdits.crossEdit`; test `Filters.countFailureOverwritten` |
| BR-COTRTLIC-016 | 1841-1847 | the trimmed description is stored with LENGTH of the 50-byte field, so it is padded to 50; an update with no change is still committed when confirmed | `TypeListInteraction.updateRecord`; test `Update.updateConfirmed` |
| BR-COTRTLIC-017 | 1856-1893 | a positive SQLCODE other than +100 matches no WHEN: no message and no commit | test `Update.updatePositiveWarning` |
| BR-COTRTLIC-013 | 826-833 | after a successful delete the whole common area is initialised (user type blank, caller lost), not only the program area | `TypeListInteraction.confirmDelete`; test `Delete.deleteConfirmed` |
| BR-COTRTLIC-014 | 1929-1937 | +100 (row already gone) is 'Delete failed with message:' and leaves the pending flag as it was | test `Delete.deleteFailed` |
| BR-COTRTLIC-026 | 1712 | a failed fetch of a page row is labelled 'C-TR-TYPE-FORWARD close' | `TypeListPageReads.readForward`; test `ScreenAndState.listReadErrors` |
| BR-COTRTLIC-026 | 1681-1691 | a failed look-ahead fetch does not set WS-DB2-ERROR | same |
| BR-COTRTLIC-004 | 634 | PF2 passes user type 'U' to COTRTUPC and no SYNCPOINT is taken; the next map names and exit message set at 640-642 are never passed | `TypeListInteraction.addScreen`; test `Navigation.pf2ToAddScreen` |
| BR-COTRTLIC-003 | 738 | the PF3 WHEN in the EVALUATE is unreachable (PF3 already did XCTL at 620) | comment in `TypeListInteraction.reentry` |
| BR-COTRTLIC-024 | 1320-1322, 1553-1554 | 2100 sets WS-NO-INFO-MESSAGE, so WHEN OTHER of 2500 is unreachable; DFHBMDAR (an attribute value) is moved into the colour byte INFOMSGC | `TypeListScreenBuilder.message`, `TypeListColor.DARK_ATTRIBUTE` |
| BR-COTRTLIC-025 | 684-691, 2089-2099 | a failed priming query ends the conversation (SEND TEXT then RETURN without TRANSID); the GO TO COMMON-RETURN after it never runs | `TypeListInteraction.connectivityFailure`; test `ScreenAndState.connectivityFailure` |

### Open questions

- **OQ-6-1-TypeList (collation).** Db2 for z/OS orders and compares CHAR TR_TYPE in EBCDIC (letters before digits).
  The adapter uses `COLLATE "C"` (byte order of the code points: digits before letters). Identical for the two-digit
  numeric codes the type filter enforces; different if a code with letters exists (checked: 'A1' sorts after '10').
  Decide whether codes are guaranteed numeric or an EBCDIC-order collation is needed.
- **OQ-6-2-TypeList (LIKE).** Db2 LIKE without ESCAPE has no escape character; PostgreSQL's default escape is
  backslash, so the adapter writes `ESCAPE ''`. `%` and `_` typed in the filter stay wildcards, as on Db2 (the
  filter has no character edit, BR-COTRTLIC-006). LIKE is case sensitive in both.
- **OQ-6-3-TypeList (DSNTIAC text).** The formatted Db2 message text is not reproduced; the store's message text is
  used (PostgreSQL wording). BR-COTRTLIC-026 notes that the DSNTIAC area length becomes 0 after INITIALIZE (500), so
  on the mainframe the text may be empty or a 'DSNTIAC CD' note. Needs a mainframe observation.
- **OQ-6-4-TypeList (unmapped SQLSTATEs).** Only 23503 -> -532 and no-row -> +100 are mapped. Deadlock/timeout
  (legacy -911 at 1874, MIGRATION_NOTES OQ-6-1), connection failures and any other error throw and back the task
  out, so the legacy -911 message, 'Update failed with', 'Delete failed with message:' for negative codes, the
  cursor open/fetch/close messages and the priming-query SEND TEXT are reachable only through the port (tests use
  a fake store). Decide which SQLSTATEs should map to which SQLCODEs.
- **OQ-6-5-TypeList (program area on XCTL entry).** Callers XCTL with the 160-byte common area only; COTRTLIC then
  copies DFHCOMMAREA(161:...) beyond EIBCALEN (527-531), which is undefined storage. The migration treats a missing
  program area as INITIALIZEd. Every such entry is a fresh start or re-entry that resets it anyway, except PF3 from
  a caller whose FROM-TRANID is not CTTU, where only the key matters.
- **OQ-6-6-TypeList (cursor).** Several fields can request the cursor (MOVE -1 TO ...L) in one send. The migration
  takes the first in map order, else the map's IC field TRTYPE (COTRTLI.bms). Confirm against a 3270 capture
  (BR-COTRTLIC-028 OQ).
- **OQ-6-7-TypeList (TRIM, UPPER-CASE).** FUNCTION TRIM removes spaces only; an all-space argument is treated as
  length 0 (BR-COTRTLIC-011/026 assume this; some compilers return one space). FUNCTION UPPER-CASE changes a-z only.
- **OQ-6-8-TypeList (CLEAR/PA keys).** The program issues RECEIVE MAP for every key including CLEAR and PA1/PA2,
  which on CICS carry no data (or raise MAPFAIL, not handled: no HANDLE CONDITION/RESP). The migration receives the
  map input the caller provides and then treats the key as Enter (BR-COTRTLIC-002 OQ).
- **OQ-6-9-TypeList (LOW-VALUES in host variables).** Filters and keys that are LOW-VALUES on the mainframe (never
  sent as SQL values here in practice) would be rejected by PostgreSQL text parameters (NUL bytes). The start key and
  filters passed to SQL are spaces or digits on every path found; no mapping added.
- **OQ-6-10-TypeList (COUNT overflow).** SELECT COUNT(1) INTO PIC S9(4) COMP-3 (155, 1805) would overflow above
  9999 rows; the migration keeps an int. Only "= 0" is tested.
- **OQ-6-11-TypeList (PF10 on an unchanged update).** A confirmed update whose text equals the stored one is still
  executed and committed (1211 only warns). Kept.

### Guard hook, kit

- No shell guard-hook blocks were met.
- Kit findings are in `modernization/ablation/poc/wave-2-COTRTLIC.md`.

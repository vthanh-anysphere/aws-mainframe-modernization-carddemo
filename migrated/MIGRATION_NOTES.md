# Migration notes

Decisions, suspected legacy defects (flagged, not fixed) and treatments for products below deep kit support. Rule ids refer to `modernization/rules/programs/<PROGRAM>.json`.

## Scope `shared` (foundation)
- Package `com.example.modernization.shared`.
- `record.AccountRecord`: CVACT01Y (`app/cpy/CVACT01Y.cpy:4-18`). It decodes the 300-byte fixed record with the copybook byte offsets, uses `BigDecimal` scale 2 for every `S9(10)V99`, and leaves the dates as text (phase 4 decision).
- `record.CardDemoCommarea`: COCOM01Y. It is mutable because the legacy programs update the COMMAREA field by field across XCTL.
- `record.ScreenText`: COTTL01Y titles and CSMSG01Y messages, with their exact padding.
- `cobol.Pic`: PIC X padding and truncation, unsigned PIC 9 truncation, and the zoned-decimal overpunch codec (`{`, `A`-`I`, `}`, `J`-`R`).
- `account.AccountRepository`: a read-only port to the account master. ACCTDATA stays the legacy system of record (`scopes/poc/SCOPE.md`). `JdbcAccountRepository` reads the `account` table from Flyway V1. In a live coexistence setup, an adapter to the VSAM file through the legacy bridge would replace it.
- Not generated: Java types for owned copybooks whose stores are in no scope yet (CVACT03Y, CVCUS01Y, CVTRA05Y, CIPAUDTY, CIPAUSMY), and for the IMS plumbing (IMSFUNCS, PAUTBPCB). Procedure copybooks (CSSETATY, CSSTRPFY, CSUTLDWY) are realised inside the programs that copy them.
- Configuration: the datasource comes from environment variables. No credential is stored in the repository.

## Scope `poc`
- Packages: `com.example.modernization.poc.{common,cobtupdt,coacct01,codate01,cotrtupc,cotrtlic}`. Each program has its own package, service class, repository port, JDBC adapter and tests.
- Products below deep support:
  - **IBM MQ** (COACCT01, CODATE01) sits behind the `poc.common.MessageQueues` port, which keeps MQI completion and reason codes. A broker adapter is chosen at deployment. Queue names are unchanged (CARD.DEMO.REPLY.ACCT, CARD.DEMO.REPLY.DATE, CARD.DEMO.ERROR, and the request queue from the trigger message).
  - **CICS** is replaced by `poc.common.ScreenExchange` (COMMAREA plus BMS-map contract) behind REST (`POST /api/cics/CTLI`, `POST /api/cics/CTTU`).
  - **ASKTIME/FORMATTIME** reads an injectable `java.time.Clock`.
  - No Assembler and no LE callable services are used in this scope.
- Boundary decisions as coded: XCTL to COADM01C returns `Response.xctl("COADM01C", ...)` for the facade. COTRTLIC F2 returns `xctl("COTRTUPC")`. ACCTDATA is read through `shared.account.AccountRepository` only.
- Db2 to PostgreSQL: `poc.common.SqlCode` maps SQLSTATE back to SQLCODE (23505 -> -803, 23503 -> -532, 40001/40P01/55P03 -> -911). COBTUPDT uses one transaction with a savepoint per statement to keep Db2 statement-level atomicity.

### COBTUPDT


Package `com.example.modernization.poc.cobtupdt`.

## Classes
- `Cobtupdt` (@Service): paragraphs 0001-2001 + 9999; `run(Iterable<String>)` returns the SYSTSPRT lines and the return code.
- `InputRecord`: WS-INPUT-REC (53 bytes: type X(1), number X(2), desc X(50)).
- `TransactionTypeMaintenance`: port for the three static SQL statements; returns the Db2 SQLCODE (`poc.common.SqlCode`).
- `JdbcTransactionTypeMaintenance` (@Repository): JdbcClient, binds `tr_type` as X(2) and `tr_description` blank-padded to 50.
- `MntTrDb2JobRunner` (`ApplicationRunner`, `@ConditionalOnProperty(carddemo.job=MNTTRDB2)`).
- Tests: `CobtupdtTest`, `MntTrDb2JobRunnerTest` (fake `InMemoryTransactionTypeMaintenance`: -803 / +100 / -532), `JdbcTransactionTypeMaintenanceIntegrationTest` (PostgreSQL, `CARDDEMO_IT_DB_URL`).

## Running
```
SPRING_DATASOURCE_URL=jdbc:postgresql://<host>:5432/<db> SPRING_DATASOURCE_USERNAME=<user> \
java -jar carddemo-migrated-0.1.0-SNAPSHOT.jar --carddemo.job=MNTTRDB2 \
     --spring.main.web-application-type=none --input=<INPFILE> --output=<dir>
```
Writes `<dir>/SYSTSPRT.txt` (one line per DISPLAY, trailing spaces kept, `\n` endings, ISO-8859-1) and `<dir>/RETURN-CODE.txt` (`0`, `4`, or `ABEND`). Nothing from the job goes to stdout (only Spring logging). `--spring.main.web-application-type=none` must be passed on the command line (no EnvironmentPostProcessor: that would need a META-INF registration outside this package).

## Decisions
- **Unit of work (BR-COBTUPDT-008):** the runner runs the whole file in one `TransactionTemplate` (Spring's `TransactionTemplate` bean) committed at the end, like DSN RUN's single unit of work. If an unexpected exception occurs (the equivalent of an abend), the whole run is rolled back.
- **Statement atomicity (BR-COBTUPDT-003..008):** after any failed statement, PostgreSQL marks the transaction failed (25P02, "current transaction is aborted"), and every later statement would fail. Db2 undoes only the failing statement. `JdbcTransactionTypeMaintenance` therefore runs each statement in a nested transaction (`PROPAGATION_NESTED`, which is a JDBC SAVEPOINT) and rolls back to that savepoint on error, so later records still run and the earlier ones commit. The integration test `failedStatementDoesNotAbortTransaction` and a real `java -jar` run against PostgreSQL 16 both confirm this.
- SQLCODE mapping uses the shared `SqlCode`: 23505 maps to -803, 23503 to -532 (ON DELETE RESTRICT), and 0 rows updated or deleted to +100.
- **Fixed records (BR-COBTUPDT-013):** a trailing CR is dropped, a short line is blank-padded to 53, and a longer one is truncated to 53. The file is read as ISO-8859-1, so one byte is one character.
- **WS-RETURN-MSG (BR-COBTUPDT-011):** an 80-char buffer overlaid by STRING from position 1 and never cleared, so leftover text from an earlier message is reproduced. 9999-ABEND DISPLAYs all 80 chars.
- **WS-VAR-SQLCODE PIC ----9 (BR-COBTUPDT-007):** floating minus with 4 digit positions. Magnitudes over 9999 lose their high-order digits (-10803 becomes ` -803`).
- **Open failure (BR-COBTUPDT-012):** legacy shows `OPEN FILE NOT OK` and then loops forever on an unopened file, until the step is cancelled and backed out. The Java writes `OPEN FILE NOT OK`, applies nothing, and writes `ABEND` to RETURN-CODE.txt. This deviates from legacy because an endless loop cannot be reproduced usefully. Needs SME confirmation.
- The schema is `public.transaction_type` (Flyway V2), not `CARDDEMO.` (BR-COBTUPDT-016). RC 4 stays a constant.

## Suspected defects reproduced (not fixed)
- BR-COBTUPDT-008: 9999-ABEND does not stop or roll back. RC is set to 4 and later lines still commit.
- BR-COBTUPDT-011: residue in the error message, e.g. `No records found.TRANSACTION_TYPE table. SQLCODE: -803`.
- BR-COBTUPDT-010: positive SQLCODE warnings (other than +100 on UPDATE/DELETE) are silent.
- BR-COBTUPDT-009: codes are not validated as numeric, and blank descriptions are accepted.
- BR-COBTUPDT-015: the description is stored blank-padded to 50 in a VARCHAR(50) column.
- BR-COBTUPDT-013: read status other than end of file is unchecked. There is no equivalent in Java line I/O; an I/O error aborts the run and rolls back.

### COACCT01


Package `com.example.modernization.poc.coacct01`.

## Classes
- `Coacct01`: `run(String triggerQueueName)` (MQTM-QNAME from the trigger message) and `run(CicsTrigger)` (also models a RETRIEVE failure). One call is one CICS task. The constructor takes `(MessageQueues, AccountRepository[, Consumer<String> jobLog])`.
- `CicsTrigger`: RETRIEVE RESP/RESP2 plus MQTM-QNAME. `MqErrorRecord`: the MQ-ERR-DISPLAY 113-byte layout.
- These are plain classes, not Spring beans: the app has no `MessageQueues` bean yet, so a bean here would break context start-up. The deployment's broker adapter configuration wires them. There is no REST or UI.
- Tests: `Coacct01Test` (19 tests) with `InMemoryMessageQueues` and `InMemoryAccountRepository`, built from `../app/data/ASCII/acctdata.txt` via `AccountRecord.fromFixed` (50 accounts).

## MQ target decision
- Port `poc.common.MessageQueues` (MQOPEN/MQGET/MQPUT/MQCLOSE + SYNCPOINT); the broker adapter (IBM MQ JMS, or another broker) is chosen at deployment. Completion and reason codes keep their MQI values (2033, 2080, 2085 ...) because they appear in the error records.
- Queues: request queue = trigger queue (MQTM-QNAME, X(48)); replies on `CARD.DEMO.REPLY.ACCT` (fixed; the request's ReplyToQ is ignored, BR-COACCT01-003); errors on `CARD.DEMO.ERROR`. Queue names go to the port with trailing blanks trimmed; error records carry them padded to 48.
- GET: 5000 ms wait, 1000-byte maximum. The loop ends only on reason 2033. Any other non-OK result, warnings included (for example 2080 for a message over 1000 bytes), is `INP MQGET ERR:` (BR-COACCT01-006/020).
- **Syncpoints (BR-COACCT01-021):** `commit()` before every GET except the first (4000-MAIN-PROCESS), and once at the normal end of the task (CICS RETURN), after the closes. Every error path ends normally, so it commits: the request is consumed, the error record is committed, and no reply is sent. A `Coacct01.TransactionAbend` (ASRA or AICA) means no commit; the adapter must back out (the port has no rollback call).
- **Ids (BR-COACCT01-016/018):** the reply MsgId is the request MsgId and the reply CorrelId is the request CorrelId. Error records carry the descriptor's current ids: the request's after a GET, or `MQMI_NONE`/`MQCI_NONE` (24 zero bytes) before the first GET. The adapter must generate an id when it sees NONE.
- Format MQSTR / CCSID Q-MGR are not modelled in `Message`; the adapter must put text in the queue manager's code page.

## Decisions
- **Receive buffer (BR-COACCT01-008):** a reused 1000-char buffer, overlaid by each GET for the message length only. It is never cleared, and every reply is also moved into it, so a short request inherits positions 5-15 of the previous reply (test `shortRequestInheritsPreviousReply`). Its content before the first GET is undefined in legacy (no VALUE clause); the Java starts with spaces.
- **WS-KEY > 0 without a NUMERIC test (BR-COACCT01-009):** the value comes from the low nibble of each character's IBM-037 code (as PACK does), so a space counts as 0 and 'A' as 1. A nibble above 9 (for example ':') raises `TransactionAbend("ASRA")` (S0C7). This is an assumption about compiler behaviour and an open question for the SME. Java `&&` short-circuits, so the key is evaluated only when the function is `INQA`.
- **ACCTDAT read (BR-COACCT01-011/015):** an all-digit key calls `AccountRepository.findById`: present means NORMAL, absent means NOTFND(13). A key with non-digits cannot match a VSAM key, so it is NOTFND. A repository exception maps to RESP IOERR(17), RESP2 0, giving the error record `ERROR WHILE READING ACCTF` with codes `17`/`00000`. The exact RESP for a real VSAM failure varies.
- **Termination (BR-COACCT01-022):** CICS RETURN is an internal unwinding exception. Open flags are never cleared, so a close failure re-runs 8000. The program's flag names are kept (REPLY-QUEUE-OPEN = input queue). Re-entry is capped at 32, after which the task is treated as a runaway: `TransactionAbend("AICA")`, no commit. Legacy would loop or recurse without end.
- **Amounts (BR-COACCT01-013):** `Pic.encodeSignedZoned(v, 12, 2)` gives `{`/`A-I` for positive and `}`/`J-R` for negative last digits.
- The job log (DISPLAY) goes to an injectable consumer; it defaults to an SLF4J WARN logger.

## Suspected defects reproduced (not fixed)
- BR-COACCT01-002: the RESP2 self-move means the RETRIEVE text always shows `00000000`; the step name is misspelt `CICS RETREIVE`.
- BR-COACCT01-015: the literal is cut to 25 chars (`ERROR WHILE READING ACCTF`).
- BR-COACCT01-018: codes are unsigned and truncated to 2 or 5 digits; code fields keep the last MQ call's values.
- BR-COACCT01-022: a reply-close failure records the input queue name; a failed error-queue close reports to that same queue.
- BR-COACCT01-023: MQ-MSG-COUNT is incremented and never used.
- BR-COACCT01-003: ReplyToQ is ignored (it is not even exposed by `MessageQueues.Message`).

### CODATE01


Package `com.example.modernization.poc.codate01`.

## Classes
- `Codate01`: `run(String triggerQueueName)` and `run(CicsTrigger)` (RETRIEVE failure). One call is one CICS task. The constructor takes `(MessageQueues, java.time.Clock[, Consumer<String> console])`; inject the shared `PocConfig.clock()` bean.
- `CicsTrigger`, `MqErrorRecord` (the MQ-ERR-DISPLAY 113 bytes) are duplicated from `coacct01` so that each program package stands alone.
- These are plain classes, not Spring beans: there is no `MessageQueues` bean yet; the deployment's broker adapter configuration wires them. There is no REST or UI.
- Tests: `Codate01Test` (15 tests) with `InMemoryMessageQueues` and `Clock.fixed`.

## MQ target decision
- Port `poc.common.MessageQueues`; the broker adapter is chosen at deployment, and MQI completion and reason codes are kept.
- Queues: request queue = trigger queue (MQTM-QNAME); replies on `CARD.DEMO.REPLY.DATE` (fixed; ReplyToQ ignored, BR-CODATE01-002); errors on `CARD.DEMO.ERROR`, opened first (BR-CODATE01-003). If that open fails, the error goes only to the console.
- GET: 5000 ms wait, 1000-byte buffer. The loop ends only on 2033 (BR-CODATE01-007). A message over 1000 bytes gives 2080 and `INP MQGET ERR:`, and stays queued (BR-CODATE01-008).
- **Syncpoints (BR-CODATE01-007/013):** `commit()` before each GET except the first, and at the normal end of the task after the closes. Every failure path ends normally and commits, so a request whose reply failed is consumed with no reply. `Codate01.TransactionAbend` means no commit; the adapter must back out.
- **Ids (BR-CODATE01-006):** the reply MsgId is the request MsgId and the reply CorrelId is the request CorrelId. Error reports carry the descriptor's current ids, or `MQMI_NONE`/`MQCI_NONE` (24 zero bytes) before any GET.

## CICS ASKTIME/FORMATTIME equivalent
- ASKTIME is `LocalDateTime.now(clock)`; the clock's zone stands for the CICS region's local time. FORMATTIME `MMDDYYYY DATESEP('-')` is `MM-dd-uuuu`, and `TIME TIMESEP` is `HH:mm:ss` (24-hour, seconds truncated, not rounded).
- Reply: `SYSTEM DATE : MM-DD-YYYYSYSTEM TIME : HH:MM:SS` (46 chars, no separator), blank-padded to 1000 (BR-CODATE01-004). Parity runs need a pinned `Clock`.

## Decisions
- The request content is never examined (BR-CODATE01-005). The 1000-char receive buffer is still modelled as reused, for symmetry with COACCT01; its content is unused.
- **Termination (BR-CODATE01-012):** the flag names and the wrong queue name in the reply-close error are kept, and flags are never cleared. Re-entry of 8000 is capped at 32 and then raises `TransactionAbend("AICA")` (runaway). Legacy would loop without end.
- **Connection handles (BR-CODATE01-015):** the two handle fields are both the default connection. The port has a single connection, so the behaviour is the same.
- The console (DISPLAY) goes to an injectable consumer; it defaults to an SLF4J WARN logger.

## Suspected defects reproduced (not fixed)
- BR-CODATE01-011: RESP2 always shows `00000000` in `RESP: ` + 8 + 8 + `END`; codes lose their sign.
- BR-CODATE01-012: the reply-close failure reports the request queue name; close failures of the request and reply queues are not reported; a failed error-queue close reports to that same queue.
- BR-CODATE01-013: a failed reply put still commits the consumed request.
- BR-CODATE01-014: the message counter is never used.

### COTRTUPC


Package `com.example.modernization.poc.cotrtupc`. Legacy: `app/app-transaction-type-db2/cbl/COTRTUPC.cbl` (physical lines).

## Design decisions
- **One task = one call.** `Cotrtupc.handle(ScreenExchange.Request)` runs 0000-MAIN to COMMON-RETURN / XCTL / ABEND-ROUTINE. Paragraphs map 1:1 to private methods of an inner per-task `Task` holding WORKING-STORAGE (flags initialised to spaces each task, as `INITIALIZE WS-MISC-STORAGE` at 352-354 does). Legacy order of operations is kept. (BR-001, BR-020)
- **Byte-faithful text.** State and work fields are fixed-width Java strings whose chars are the legacy bytes; `'\0'` = LOW-VALUES. `SET TTUP-DETAILS-NOT-FETCHED TO TRUE` stores LOW-VALUES (first value of the 88), `INITIALIZE` stores a space; both are reproduced. (BR-020)
- **COMMAREA extension.** `CotrtupcState` (public fields, Jackson-friendly) = WS-THIS-PROGCOMMAREA (changeAction X(1), old/new type X(2), old/new desc X(50)). Returned as `programState`; clients echo it back. On re-entry both CARDDEMO-COMMAREA and the state are re-padded to their PIC widths (the 265-byte copy). (BR-020)
- **EIBCALEN = 0** is modelled as `firstEntry == true` or `commarea == null`. A re-entry with a COMMAREA but no `programState` gets an all-spaces state (legacy reads undefined bytes past 160 there; open question on BR-020).
- **CICS→REST facade.** `CotrtupcController`: `POST /api/cics/CTTU` with `{aid, fields, commarea, programState, firstEntry}` → `ScreenExchange.Response` JSON. `aid` is a key name; PF13-PF24 map to PF1-PF12 (`Cotrtupc.eibaid`, CSSTRPFY); an unknown key leaves CCARD-AID blank and is rejected as invalid (BR-002).
- **F3 / XCTL boundary (facade).** Returns `Response.xctl(CDEMO-TO-PROGRAM, commarea)` with TO-TRANID/TO-PROGRAM = FROM or CA00/COADM01C, FROM = CTTU/COTRTUPC, USER-TYPE 'A', context ENTER, LAST-MAPSET 'COTRTUP' (X(8) 'COTRTUP ' moved to X(7)), LAST-MAP 'CTRTUPA'; programState null (XCTL passes 160 bytes only). (BR-003)
- **ABEND.** `Next.ABEND`, `abendCode` "9999", `plainText` = 134-byte ABEND-DATA (code 4, culprit 8, reason 50, msg 72). Any unexpected RuntimeException is treated as HANDLE ABEND → ABEND-ROUTINE. (BR-021)
- **RECEIVE MAP model.** Input keys `TRTYPCD`, `TRTYDSC`. Absent/empty field = not received → LOW-VALUES; otherwise space-padded/truncated to the field length. Protected fields carry MDT (DFHBMPRF), so a terminal/client must echo them back as displayed; an omitted protected field behaves like an erased field (blank code → 'Tran Type code must be supplied.').
- **SEND MAP model.** Output keys = BMS field names (TRNNAME, TITLE01, CURDATE, PGMNAME, TITLE02, CURTIME, TRTYPCD, TRTYDSC, INFOMSG, ERRMSG, FKEYS, FKEY04, FKEY05, FKEY06, FKEY12), each exactly its LENGTH, rendered as displayed after ERASE: a field whose first byte is LOW-VALUES shows its INITIAL (labels, 'mm/dd/yy') or blanks; other LOW-VALUES bytes show as blanks. Attribute/colour bytes set by the program are output as `<FIELD>A` / `<FIELD>C` with the DFHBMSCA name (DFHBMPRF, DFHBMFSE, DFHBMASB, DFHBMDAR, DFHRED); absent = BMS default (FKEY04/05/06/12 DRK). `CURSOR` names the field whose L was set to -1. (BR-022, BR-023)
- **Date/time.** `java.time.Clock` (PocConfig bean); MM/dd/yy and HH:mm:ss. CURRENT-DATE is called twice in 3100; only the second value is used, so one clock read is equivalent. (BR-022)
- **Repository.** `CotrtupcTransactionTypeRepository` (select / update / insert / delete / syncpoint) returning SQLCODE + SQLERRMC; `JdbcCotrtupcTransactionTypeRepository` (JdbcClient, table `transaction_type`) maps exceptions with `poc.common.SqlCode`; 0 rows on UPDATE/DELETE → +100. Descriptions bound as TRIM(desc) padded to 50 (DCL LEN = 50 always). Test fake `InMemoryCotrtupcTransactionTypeRepository` mimics +100, -803, -532 and injected codes. Class names are prefixed to avoid Spring bean-name clashes with the COTRTLIC package. (BR-009)
- **SQLERRMC stand-in.** PostgreSQL has no Db2 message tokens; SQLERRMC := first line of the PostgreSQL message without "ERROR: " (e.g. `duplicate key value violates unique constraint "transaction_type_pk"`), max 70. SQLERRM is STRINGed as legacy does: 2 binary length bytes (rendered as chars `len>>8`, `len&0xFF`; the leading X'00' displays as a blank) + SQLERRMC X(70). Exact Db2 token text cannot be matched without a Db2 capture (no golden case for poc). (BR-010, BR-017)
- **SYNCPOINT handling.** JDBC statements run in auto-commit; `syncpoint()` is a no-op in the JDBC adapter (counted in the fake). Equivalent because legacy syncpoints only straight after a successful UPDATE/INSERT/DELETE or before XCTL with nothing pending, and failed statements change nothing (no explicit ROLLBACK anywhere; -911 is already rolled back by Db2). (BR-003, BR-009, BR-016)
- `TRIM` of all spaces gives length 0 (the description edit at 881-884 only works if so); TRIM removes spaces only, not LOW-VALUES. (BR-005)
- `TEST-NUMVAL`/`NUMVAL` implemented for both NUMVAL formats (leading or trailing sign, CR/DB, optional decimal point). (BR-004)

## Suspected defects reproduced (not fixed)
- **BR-014 – brief/catalog statement differs from the code.** On the not-found screen (state X), 1150 moves TRIM(TRTYPCDI) into TTUP-NEW-TTYP-TYPE *before* 1200 compares TRIM(TRTYPCDI) with it (697-707), so the "same key" branch is taken for **any** non-blank code: it is re-read **without the 1210 code edits or normalisation**. Typing '02' looks up 02; '5' looks up '5 ' (not '05'); 'A1' looks up 'A1', and F5 → description → F5 then **inserts code 'A1'** (or '5 '). The "different code skips the lookup, 'Transaction Desc must be supplied.'" path in the catalog/brief is unreachable (only a blank/'*' entry fails 1150's compare, and it fails the code edit). Tests: `differentCodeOnNotFoundScreen`, `notFoundScreenSkipsCodeEdits`. Catalog text for BR-014 (and the brief's "retyping '5'" parity trap) should be corrected by the analyst/SME.
- BR-001: fresh entry from COADM01C/COTRTLIC wipes the whole CARDDEMO-COMMAREA (user id, caller); F3 then always goes to CA00/COADM01C and forces USER-TYPE 'A' (BR-003).
- BR-002/BR-021: F5 is "valid" while a delete is in progress; F5 on the confirmation (state 9) falls through to 2000 WHEN OTHER → ABEND 9999.
- BR-021: 2000 sets ABEND-CODE '0001'; ABEND-ROUTINE overwrites it with '9999'. ABEND-MSG defaults to 'UNEXPECTED ABEND OCCURRED.' only when LOW-VALUES, but its VALUE is SPACES and it is never initialised, so an unexpected abend sends a blank message.
- BR-004: '.5' is accepted and stored as '00'; '-7'/'7-' become '07'.
- BR-007: case-only description changes are "No change detected" and cannot be saved.
- BR-009: no optimistic locking; concurrently deleted rows are re-inserted; descriptions stored padded to 50.
- BR-011: TABLE-UPDATE-FAILED is an 88 on WS-RETURN-MSG and is overwritten by the STRING, so failed UPDATE/INSERT ends in state C ('Changes committed to database') with the Db2 error on the error line.
- BR-012: insert error shows WS-DISP-SQLCODE from the UPDATE ('  100'); only 8 bytes of SQLERRM survive.
- BR-016: DELETE of a row already gone returns +100 → 'Delete failed with message:SQLCODE :  100:' + SQLERRM, state 6.
- BR-017: -532 does not set state 6 (stays 8, all protected, no F-key labels, info falls back to the search prompt); SQLERRM appended twice (only 15 bytes survive); the next Enter/F5 abends 9999.
- BR-018: refresh-on-cancel branch in 2000 is dead (FLG-TRANFILTER is spaces, not LOW-VALUES), so F12 never re-reads.
- BR-019: the 'Invalid key pressed' message is erased when a finished outcome resets the screen (INITIALIZE WS-MISC-STORAGE at 471).
- BR-024: 3201 moves LOW-VALUES to TRTYPCDO twice instead of TRTYDSCO (harmless after 3100). 3200 `INITIALIZE TTUP-NEW-DETAILS` on S/9/6/7/B/other changes the persisted state (reproduced).
- BR-023: F6=Add label is never enabled.
- BR-006: 9100 positive SQLCODEs other than +100 fall through to 9500 (unreachable with the PostgreSQL adapter). READ with DCL-TR-DESCRIPTION-LEN = 0 is an invalid reference modification in legacy; Java stores spaces.
- RECEIVE/SEND RESP never checked; MAPFAIL not handled (no equivalent in the facade).

## Verification
- `mvn -q -B -f migrated/pom.xml -DbuildDir=target-w1 test`: green (COTRTUPC: 44 tests run, 4 DB tests skipped).
- With `CARDDEMO_IT_DB_URL=jdbc:postgresql://127.0.0.1:5432/carddemo_test_b`: green (48 tests incl. PostgreSQL -803/-532/+100 and an end-to-end add/delete/FK-blocked flow).
- `tools/trace_check.py --programs COTRTUPC`: 0 errors, 0 warnings; all 24 rule ids are annotated in main code and named in tests.

### COTRTLIC


Package `com.example.modernization.poc.cotrtlic`. All 41 catalog rules annotated in main code and named in tests.

## CICS -> REST facade
- `Cotrtlic.handle(ScreenExchange.Request)` = one pseudo-conversational task. `POST /api/cics/CTLI` (`CotrtlicController`) takes `{aid, fields, commarea, programState, firstEntry}`; `aid` strings go through `Cotrtlic.storePfKey` (PF13-24 fold to PF1-12, unknown -> null -> treated as ENTER, BR-002).
- `programState` (`CotrtlicState`) = WS-THIS-PROGCOMMAREA. Null on a non-first entry -> INITIALIZEd state (we never read beyond EIBCALEN) (BR-040).
- XCTL F2 -> COTRTUPC, F3 -> caller or COADM01C via `Response.xctl` (BR-005/006). Priming query failure -> SEND TEXT + RETURN end (BR-003).
- Input fields keyed by BMS name without I/O suffix. Missing field = LOW-VALUES. CLEAR/PA (MAPFAIL) = all inputs LOW. Output adds `<F>.attr` (PROT/UNPROT/ASKIP), `<F>.color`, and `CURSOR` (first field with L=-1 in map order, else TRTYPE).
- SYNCPOINT = autocommit per statement. Date/time come from the injected `Clock`.

## Cursor translation
- Forward cursor `tr_type >= :start` ASC, backward `tr_type < :start` DESC, both `COLLATE "C"` (EBCDIC/Db2 order for codes) with the legacy filter predicates (`CAST(:x AS CHAR(2))`, `LIKE` on desc). Fetches are capped at 8 rows (7 plus look-ahead) (BR-014/015/016).
- `CursorResult(openSqlcode, rows, endSqlcode, closeSqlcode)`: when OPEN fails, FETCH and CLOSE report -501. +100 at end.
- COUNT result > 9999 -> -304 (S9(4) host variable overflow). UPDATE/DELETE with 0 rows -> +100. FK violation -> -532 (BR-033/034).
- LOW-VALUES keys: removed from the start key; in UPDATE/DELETE they match nothing (+100).

## Assumptions needing legacy capture
- DSNTIAC is called with message area length 0, so it returns RC 12 and the detail reads "DSNTIAC CD12" (BR-036). The message is cut to 75 chars and SQLCODE is shown with PIC ----9.

## Defects reproduced bug-for-bug
- BR-002: unknown/CLEAR/PA keys aliased to ENTER (MAPFAIL -> all inputs LOW).
- BR-012: a DB error on the filter count is reported as "no records".
- BR-017: a short previous page (< 7 rows backwards) is reported as a DB error.
- BR-018: page number is PIC 9(1): forward (n+1)%10, back abs(n-1)%10.
- BR-021: edit order 1210 -> 1230 -> 1220 -> 1290, later message overwrites earlier. The update prompt is shown even when the description has an edit error.
- BR-025: after a confirmed delete the row stays on screen until the next read.
- BR-026: after a successful delete the commarea/session context is wiped (also on the REENTER + from-other-program branch).
- BR-027: pending D/U confirmation is tied to row position, not the row or action (sticky CA flags).
- BR-029/030: description edit allows letters/digits/spaces only. A case-only change counts as no change, so the user must retype because the screen redisplays the stored text.
- BR-031: update not-found (+100), deadlock (-911) and other failures each show their legacy message and keep the update pending.
- BR-032: saved description always padded to 50 (verified via octet_length in IT).
- BR-036: see DSNTIAC assumption above.
- BR-037: look-ahead fetch failure is not treated as an error: the next-page indicator is still set. A fetch error before the page fills gives the legacy 'close' message.
- BR-039: user type forced to admin ('A') on entry and exit.
- BR-041: dead "filters changed" shortcut kept unreachable.
- INFOMSG centring: mid=(45-len)/2+1, truncated.
- `WS-IN-TYPE-CD = 0` compared as "0 " (no visible difference).

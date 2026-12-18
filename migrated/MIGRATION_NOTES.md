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

## COACCT01 (scope poc) — `poc.accountinquiry`

Shape copied from `reference.settlement`: `domain` holds the record layouts and the values (`AccountInquiryRequest`,
`AccountReplies`, `ErrorDisplay`, `RequestBuffer`; the only classes with offsets), `application` holds the ports and
the use case `AnswerAccountInquiries`, `adapter` holds the wiring, a store-backed `AccountFile` over the shared
`AccountStore` and an in-memory queue manager. The task's working storage (MQ-ERR-DISPLAY, open flags, queue names,
MQ-BUFFER, MQ-MSG-COUNT) is one immutable value passed from paragraph to paragraph. Shared contracts are imported,
not redefined: `Account`, `CopybookLayouts.ACCOUNT_RECORD`, `AccountStore`.

Reproduced quirks (not fixed):
- BR-COACCT01-002: the trigger failure text is 'RESP: ' + RESP(8) + RESP2(8) + 'END', but `MOVE WS-CICS-RESP2-CD TO
  WS-CICS-RESP2-CD` never fills the display field, so RESP2 always shows 00000000. The source label is the
  misspelt 'CICS RETREIVE' (`COACCT01.cbl:200`).
- BR-COACCT01-004: MQ-BUFFER is never cleared between gets and 4100-PUT-REPLY moves each reply into it
  (`COACCT01.cbl:466`), so a request shorter than 15 characters takes the rest of its function and key from the
  previous *reply* (the rule's open question says "previous request"; it is the previous reply).
- BR-COACCT01-005: any function other than 'INQA', or key 0, gets 'INVALID REQUEST PARAMETERS ACCT ID : ' + key +
  'FUNCTION : ' + function, with no space before 'FUNCTION'.
- BR-COACCT01-007/008: amounts go out as stored, signed zoned decimal with an overpunched last digit
  (`00000001580{`), unedited; dates and labels are concatenated without separators.
- BR-COACCT01-010: the CICS READ RESP and RESP2 are moved into the 2- and 5-digit MQ code fields (high digits lost)
  and 'ERROR WHILE READING ACCTFILE' is cut to 25 characters ('ERROR WHILE READING ACCTF').
- BR-COACCT01-012/015: MQ-ERR-DISPLAY keeps the codes of the last MQ call; close failures restart 8000-TERMINATION
  with every open flag still set; 5100 (reply queue close) reports the *request* queue name (`COACCT01.cbl:592`).
- BR-COACCT01-013/014: the SYNCPOINT runs before every get but the first, so the last request *is* committed by
  the SYNCPOINT before the final empty get; "no commit after the last request" in BR-COACCT01-014 only holds for the
  error paths. MQ-MSG-COUNT (9(09), no ON SIZE ERROR) is counted but never reported.
- Replies to the export data: zip is always 'A000000000' and group id blank in `acctdata.txt`, so the reply shows
  'GROUP ID :' followed by spaces.

Deviations, each confined to a case the in-memory harness cannot reach in production terms:
- BR-COACCT01-015: a close that fails again during the restarted termination would recurse in COBOL until the CICS
  stack is exhausted. The Java allows one restart and then throws `ShutdownRestartException` carrying MQ-ERR-DISPLAY.
- BR-COACCT01-005: WS-KEY is PIC 9(11) and is only compared for INQA requests; non-digit content raises
  `InvalidNumericDataException` (the platform's NUMVAL-style guard) instead of the compiler's undefined comparison.
- A request longer than 1000 characters is refused by `RequestBuffer.receive` (MQGET would truncate with a
  warning reason code that is not in the export).

Open questions:
- OQ-COACCT01-1: the CICS READ RESP values (DFHRESP(NORMAL), DFHRESP(NOTFND)) are not in the export, so the
  store-backed adapter maps "row" to Found and "no row" to NotFound and cannot produce `AccountRead.Failed`; a store
  exception propagates. The CICS RESP codes a VSAM error would carry need the CICS team.
- OQ-COACCT01-2: MQ completion/reason codes (MQCC-OK, MQRC-NO-MSG-AVAILABLE) are not in the export; the adapter
  decides "ok" and "no message", and the codes stay opaque ints in the error record.
- OQ-COACCT01-3: the module README message formats (`app/app-vsam-mq/README.md:99-128`, 'ACCT' + request id)
  contradict the code ('INQA' + 9(11) key). The code is followed; a README-format request gets the INVALID reply.
- OQ-COACCT01-4: the error record's MQMD message id and correlation id carry over from the last request in COBOL;
  that belongs to the deferred MQ adapter.
- OQ-COACCT01-5: SAVE-REPLY2Q (the requester's reply-to queue) is saved but never used; confirm requesters always
  read CARD.DEMO.REPLY.ACCT.

Assumptions: MQ-BUFFER starts as spaces and MQ-MSG-COUNT as zero (no VALUE clauses); US-ASCII with overpunched
signs as for the shared record files; the zoned MOVE preferred-sign question does not arise because every amount in
the export ends in '{'.

## CODATE01 (scope poc) — `poc.dateinquiry`

Shape copied from `poc.accountinquiry` (itself on `reference.settlement`): the MQ skeleton (ports, `MqOutcome`,
sealed results, `ServiceRun`, `ShutdownRestartException`, the in-memory queue manager and the paragraph structure of
the use case) is duplicated, not shared, because ArchUnit keeps slices independent and neither platform nor shared
offers a request/reply skeleton. Date-specific parts: `domain.DateReply` (FORMATTIME output as `RecordLayout`s,
filled with `PicNumber` and `CobolDates.toCcyymmdd`), the `CicsClock` port (ASKTIME), and `adapter.clock.SystemCicsClock`.

Reproduced quirks (not fixed):
- BR-CODATE01-002: same RESP2 slip as COACCT01 (`CODATE01.cbl:151`); here the label is spelt 'CICS RETRIEVE'.
- BR-CODATE01-004: the request is never examined; empty, 1000-character or account requests all get a date reply.
  REQUEST-MSG-COPY is filled (`CODATE01.cbl:294`, `:322`) but never read; the 'ACCTDAT' literal (`:116`) is unused.
- BR-CODATE01-006: 'SYSTEM DATE : ' + MM-DD-YYYY + 'SYSTEM TIME : ' + time, no space between date and label.
- BR-CODATE01-011: same close-failure restart and same 5100 defect (request queue name, `CODATE01.cbl:496`).
- BR-CODATE01-010: as for COACCT01, the last request is committed by the SYNCPOINT before the empty get
  (`CODATE01.cbl:275-277`), although the rule text says no commit follows the last request.

Deviations: the bounded termination restart, as for COACCT01.

Open questions:
- OQ-CODATE01-1: `TIMESEP` is coded without a value (`CODATE01.cbl:352`); the CICS default separator is not in the
  export. The separator is the setting `dateinquiry.time-separator`, ':' assumed.
- OQ-CODATE01-2: FORMATTIME TIME is assumed to be a 24-hour hh/mm/ss; confirm with the CICS team.
- OQ-CODATE01-3: ASKTIME/FORMATTIME use the CICS region's local time; the region's time zone is not in the export.
  The adapter uses the JVM default zone (`Clock.systemDefaultZone()`); confirm the target zone.
- OQ-CODATE01-4: as OQ-COACCT01-2 and -4 (MQ codes, error record descriptors) and OQ-COACCT01-3 (README formats,
  'DATE' request at `README.md:101-104`; here harmless because the content is ignored).

Assumptions: MQ-MSG-COUNT starts at zero; the only timestamp in the export, DEFINETIME(23/03/23 15:10:46) of
`csd/CRDDEMOM.csd:14`, is used as the test clock and reads as 2023-03-23 in either yy/mm/dd or dd/mm/yy order.

## COTRTLIC (scope poc, phase 6 wave-2) — `poc.typelist`

Shape copied from `reference.settlement`: a use case (`ListTransactionTypes`) taking a request record and returning
a reply record, ports in `application`, in-memory and JDBC adapters, a REST controller and a configuration class in
`adapter`. One CICS task is one call; nothing is kept between calls except the 2000-byte COMMAREA, which the
adapter (`adapter.record.TypeListCommarea`) decodes into `SessionArea` (the shared `CARDDEMO_COMMAREA` record,
passed through byte for byte) and `ListState` (WS-THIS-PROGCOMMAREA, 427 bytes) and encodes again on reply.
The reply is sealed: `SendMap` (map + COMMAREA for RETURN TRANSID(CTLI)), `Transfer` (XCTL) or `SendText`.

Facade boundary:
- PF3 hands control to COADM01C, or to the caller recorded in the session, through `LegacyNavigation`; the adapter
  `CicsProgramNavigation` only returns a `Handoff(program, 160-byte session)` for the front end or a CICS bridge.
- PF2 goes to COTRTUPC through the `TypeMaintenanceGateway` port (`CotrtupcGateway`), same handoff shape.
- DSNTIAC is the `SqlMessageFormatter` port; the adapter returns RC 0 and the database's own diagnostic text.
- `TypeListConfiguration` and `TypeListController` exist only with `carddemo.typelist.jdbc-url`; the default
  context has no DataSource.

Primitive added to `platform.cobol`: `Alphanumeric` (MOVE padding/truncation, LOW-VALUES, FUNCTION TRIM, UPPER-CASE,
INSPECT CONVERTING, padded comparison, NUMERIC class test), with a jqwik property for MOVE.

Reproduced quirks (not fixed):
- BR-COTRTLIC-016: the page number is PIC 9(1): page 9 + 1 is stored as 0 and shown as page 1 after the read;
  0 - 1 is stored as 1 (`PicNumber 9(1)` with truncation).
- BR-COTRTLIC-018: page up with fewer than 7 earlier rows is a Db2 error (+100 included); the rows already read sit
  at the bottom and the first key is not updated. A failed backward OPEN does not stop the fetches.
- BR-COTRTLIC-019: 'No previous pages to display' is set at display time, so it also appears when PF7 arrives on
  page 1 from page 2, replacing any Db2 message of that read.
- BR-COTRTLIC-024: the selection reset in 1210 never fires (change switches still blank); a D/U typed with a new
  filter applies to the same row of the new list, prompt suppressed.
- BR-COTRTLIC-026: U pending, then D on the same row with PF10 deletes immediately.
- BR-COTRTLIC-029: a successful delete clears the whole CARDDEMO-COMMAREA (user id and type included).
- BR-COTRTLIC-032: 'No change detected' is not an error and PF10 still updates (case-only changes are saved).
- BR-COTRTLIC-034: the updated description is stored padded to 50 characters.
- BR-COTRTLIC-036: WS-LONG-MSG is built with STRING, which does not pad; a shorter second message in the same task
  keeps the tail of the first (`Db2ErrorMessage.stringInto`). The screen shows its first 75 characters.
- BR-COTRTLIC-037: a page-row fetch failure is reported as 'C-TR-TYPE-FORWARD close'; a look-ahead fetch failure
  as 'C-TR-TYPE-FORWARD fetch' without setting WS-DB2-ERROR.
- A failed count (9100) sets its Db2 message, then 1290 sees the count still 0 and overwrites it with
  'No Records found for these filter conditions'.
- CA-DELETE-SUCCEEDED / CA-UPDATE-SUCCEEDED are LOW-VALUES, the same value as 'not requested'; INITIALIZE leaves a
  space, which is neither 88-level (`Indicator.UNSET`).
- An invalid type filter is remembered and resets paging, so the page number shows 0.

Assumptions:
- A-COTRTLIC-1: INITIALIZE of WS-THIS-PROGCOMMAREA sets the named rows under its FILLER group to spaces (not
  LOW-VALUES), so 'row empty' (EQUAL LOW-VALUES) is false for initialized rows.
- A-COTRTLIC-2: FUNCTION TRIM removes spaces only, and of an all-space argument returns a zero-length value.
- A-COTRTLIC-3: a COMMAREA shorter than 587 bytes restores an initialized list state; a shorter session part is
  padded with spaces (the legacy program would read past EIBCALEN).
- A-COTRTLIC-4: when a cursor OPEN fails, the following FETCH and CLOSE outcomes repeat the OPEN outcome
  (`CursorPage`); only WS-DB2-ERROR is affected, as the message is already set.
- A-COTRTLIC-5: tests need more than 7 rows for paging and a row without categories for a successful delete; rows
  08-16 'SYNTHETIC TYPE n' are synthetic. All seven DB2LTTYP rows have DB2LTCAT categories, so deleting them is -532.
- A-COTRTLIC-6: each statement autocommits; this matches SYNCPOINT after successful update/delete and the implicit
  commit at task end, as no unit of work spans two statements.
- A-COTRTLIC-7: the reply carries field values, attributes (DFHBMPRF/PRO/FSE/ASF), colours (DFHRED/BLUE/NEUTR/
  BMDAR) and cursor flags as names; their DFHBMSCA byte values are not in the export and are not modelled. The
  static BMS texts (heading 'Maintain Transaction Type', key legend) belong to the map and are not in the reply.
- A-COTRTLIC-8: the RECEIVE MAP RESP is not checked by the program; the request always carries map input.
- A-COTRTLIC-9: ORDER BY uses `COLLATE "C"` (byte order). Db2 on z/OS orders EBCDIC; for the two-digit codes in the
  export the orders agree, for codes mixing letters and digits they do not.

Open questions:
- OQ-COTRTLIC-1: WS-DSNTIAC-MESG-LEN (VALUE +720) sits inside WS-MISC-STORAGE, which is INITIALIZEd every task,
  so DSNTIAC receives a message area length of 0. What DSNTIAC returns then is not in the export; the port receives 0.
- OQ-COTRTLIC-2: the DSNTIAC text itself is not imitated; the adapter passes the PostgreSQL diagnostic text.
- OQ-COTRTLIC-3: SQLSTATEs other than 23503 (-532) and no-row (+100) have no SQLCODE in the export: -911 cannot be
  produced from PostgreSQL deadlock/serialization states (40P01, 40001) without a DBA decision, so they throw
  `UnmappedSqlStateException`; so does a failed priming query or cursor.
- OQ-COTRTLIC-4: `app/data/ASCII/trantype.txt` spells the descriptions in mixed case ('Reversal', line 6) while
  DB2LTTYP.ctl loads upper case with 'REVERAL' (line 22); which load the parity harness uses decides the expected
  descriptions. Tests use DB2LTTYP.ctl, the Db2 load.
- OQ-COTRTLIC-5: `golden/poc-cotrtlic-list-page` has inputs only, so nothing here is measured against outputs yet.

## COTRTUPC (scope poc, wave-1) — `poc.typeupdate`

Transaction CTTU, map CTRTUPA in mapset COTRTUP: view, change, add and delete a CARDDEMO.TRANSACTION_TYPE row.

Shape copied from `reference.settlement`: request/reply records (`ScreenRequest`, sealed `ScreenReply` with
`SendMap`, `Transferred`, `Abended`), the program's COMMAREA as an explicit `ProgramState` value carried by the
caller, ports in `application` (`TransactionTypeTable`, `LegacyProgramFacade`, `TaskClock`), domain rules as
values (`InputEdits` for 1150/1200, `ScreenPainter` for 3000-3391, `ReturnMessage` X75, `InfoMessage` X40,
`AbendData`, `SqlResult`), adapters for memory, JDBC, the legacy hand-off and HTTP. The stateful jqwik
`ActionChain` test (`TypeUpdateStatefulPropertyTest`) follows `SettlementStatefulPropertyTest`. Conventions of
`poc.maintenance` (execute* port names, `UnmappedSqlStateException`, SQLCODE constants with citations) were
copied, not imported. Shared types used: `shared.domain.TransactionType`, `CopybookLayouts.CARDDEMO_COMMAREA`
(passed to the use case as a `RecordLayout`, because `application` cannot import `shared.adapter`).

Boundary: `navigation:COTRTUPC->COADM01C` is `facade` (SCOPE.md). F3 performs the SYNCPOINT and returns
`Transferred(LegacyHandOff(program, 160-byte CARDDEMO-COMMAREA))` through the `LegacyProgramFacade` port;
`XctlHandOffFacade` is the adapter. The target is CDEMO-FROM-PROGRAM when set, else COADM01C
(`COTRTUPC.cbl:438-460`), so a return to COTRTLIC goes through the same facade until COTRTLIC is migrated.
The HTTP adapter (`POST /transactions/cttu`, only with `carddemo.typeupdate.jdbc-url` set) answers XCTL with the
program name and the encoded area.

Reproduced quirks (not fixed):
- BR-COTRTUPC-003/006: every task starts from INITIALIZEd working storage (`COTRTUPC.cbl:352-354`); only the
  2000-byte COMMAREA carries state; F12 in S, R or X and the finished states (C, L, F, B with empty old details,
  7, 6) restart as a first entry (`COTRTUPC.cbl:405-419`).
- BR-COTRTUPC-005: F5 is valid only in N, X and the delete states 9, 8, 7, 6; F4 only in S and 9; Enter in every
  state but 9 (`COTRTUPC.cbl:582-602`). An invalid key shows 'Invalid key pressed'.
- BR-COTRTUPC-013: codes typed as 1-99 without zero padding are looked up as two digits; '0' is rejected.
- BR-COTRTUPC-019: a code typed on the not-found screen is moved raw (TRIM only) into the new details by 1150
  (`COTRTUPC.cbl:671-672`) before 1200 compares it (`COTRTUPC.cbl:698-707`), so the comparison always matches
  and the raw code is looked up without the code edits: '2' looks up '2 ', 'AB' looks up 'AB'. See OQ-COTRTUPC-1.
- BR-COTRTUPC-028: descriptions are stored with all 50 characters, trailing spaces included.
- BR-COTRTUPC-032: an update or insert failure other than -911 overwrites the message text that the 88-levels
  test (`COTRTUPC.cbl:1580-1589`), so the state becomes C with 'Changes committed to database'; F is never set.
- BR-COTRTUPC-042: messages are built with STRING over the previous text from position 1 and cut at 75, so a
  shorter text keeps the tail of the longer one ('Errore of record failed').
- BR-COTRTUPC-044: the unexpected-data path moves '0001' into ABEND-CODE and then ABEND-ROUTINE replaces it with
  '9999'; the default 'UNEXPECTED ABEND OCCURRED.' is used only when the message is LOW-VALUES, which it never is.

Suspected defects (reproduced, flagged here only):
- BR-COTRTUPC-019: the rule first said a different code on the not-found screen "is not looked up"; the code
  looks it up (above), and the rule text now says so. The implementation follows the code; the test characterises the code.
- BR-COTRTUPC-044: ABEND-CODE '0001' is always overwritten; the default abend text is dead code.
- BR-COTRTUPC-032: failed writes are reported as committed (above).

Deviations, each confined to a case no test or harness can measure:
- Db2 errors without an SQLCODE in the export (anything but +100, -532 and -911) raise
  `UnmappedSqlStateException` from the JDBC adapter instead of reaching the CICS HANDLE ABEND path. The use case
  still implements the ABEND-ROUTINE for the cases the program reaches itself.
- -911 has no PostgreSQL SQLSTATE mapping here, so the JDBC adapter never produces it; the 'could not lock'
  branches (L) are tested through the port with a scripted table only.
- RECEIVE MAP MAPFAIL is not modelled: an absent field arrives as LOW-VALUES, a received one padded with spaces.

Open questions:
- OQ-COTRTUPC-1: BR-COTRTUPC-019 statement versus `COTRTUPC.cbl:671-672,698-707` (above). Resolved: the rule text
  was corrected to match the code and phase 3 re-approved; the SME question on the skipped code edits remains.
- OQ-COTRTUPC-2: the caller test at `COTRTUPC.cbl:366-370` reads CARDDEMO-COMMAREA before it is moved from
  DFHCOMMAREA. Assumed LOW-VALUES (fresh task storage), so only EIBCALEN = 0 counts as a first entry.
- OQ-COTRTUPC-3: a COMMAREA shorter than 2000 bytes is read padded with LOW-VALUES; CICS would expose whatever
  follows the area. Confirm callers always pass 2000 bytes.
- OQ-COTRTUPC-4: SQLCODEs. The user's list (+100, -532) omits -911, which the export does cite
  (`COTRTUPC.cbl:1561`, `COTRTLIC.cbl:1870`); it is used with those citations. Positive SQLCODE warnings
  (other than +100) reach the 9100/9600/9800 WHEN OTHER branches but no export value exists to test them.
- OQ-COTRTUPC-5: SQLERRM layout is assumed to be the S9(4) COMP length plus X(70) text (SQLCA), and the message
  token in tests is the placeholder 'TOKEN'; real Db2 tokens for -532/-911 are not in the export.
- OQ-COTRTUPC-6: DFHAID and DFHBMSCA byte values are not in the export; AIDs and attributes are symbolic enums.
- OQ-COTRTUPC-7: program-state bytes are encoded ISO-8859-1 so LOW-VALUES survive; the CARDDEMO part uses the
  shared US-ASCII layout. EBCDIC is out of scope as for the pilot.
- OQ-COTRTUPC-8: the parity case `poc-cotrtupc-update` is not measured (no CICS) and its request sketch has no
  COMMAREA: replayed as written it is a first entry, and after a fetch of 01 the F5 is an invalid key in state S.
  It cannot exercise BR-COTRTUPC-027 without a recorded prior state. `TypeUpdateControllerTest.paritySketch`
  replays it.
- Catalog open questions carried over unanswered: rules 002, 003, 005, 007, 008, 010, 013, 014, 016, 019, 020,
  021, 023, 025, 028, 030, 032, 033, 034, 037, 038, 041, 044, 045 of `modernization/rules/programs/COTRTUPC.json`.

Assumptions:
- `platform.cobol.Intrinsics` (TRIM, UPPER-CASE, TEST-NUMVAL, NUMVAL) was added with tests; TRIM removes spaces
  only and an all-space value trims to length 0. A sibling wave adding the same primitive should merge, not fork.
- The task clock (ASKTIME/FORMATTIME) is a port; the domain never reads the time.
- Each HTTP task opens its own table connection and rolls back anything not committed by a SYNCPOINT when it
  ends, as CICS does at task end.
- `modernization/evidence/<wave>.md` (skill step 1) was not written in this worktree; the evidence for this
  wave is these notes and the tests.

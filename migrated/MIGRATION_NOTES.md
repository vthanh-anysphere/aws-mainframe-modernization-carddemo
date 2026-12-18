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

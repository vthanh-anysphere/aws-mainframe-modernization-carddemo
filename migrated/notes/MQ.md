# poc.mq: COACCT01 (CDRA) and CODATE01 (CDRD)

Package `com.example.modernization.poc.mq`. The rule ids are in `modernization/rules/programs/COACCT01.json` and `CODATE01.json`.

## Decisions
| Topic | Decision |
|---|---|
| MQ access | `MessageQueue` port: open (input-shared / output), get with wait, put, close, commit, backout. Every get and put is under syncpoint, as in the legacy code. `InMemoryMessageQueue` is the test adapter. Until a JMS adapter exists, `MqConfiguration` registers it as the fallback bean (`@ConditionalOnMissingBean`). |
| MQ codes | `MqStatus` carries the raw condition/reason codes plus a classification (OK / NO_MESSAGE_AVAILABLE / FAILED) made by the adapter, because MQCC-OK and MQRC-NO-MSG-AVAILABLE are in the missing CMQV. The programs only test the classification. The raw numbers go into the error record unchanged. |
| Shared paragraphs | The two programs are identical outside 4000-PROCESS-REQUEST-REPLY, the reply queue name and the retrieve step name. `MqRequestReplyProgram.Task` holds the shared paragraphs: 1000, 2100/2300/2400, 3000, 4000-MAIN, 4100, 9000, 8000, 5000/5100/5200. Each method is annotated with both programs' rule ids. |
| Trigger | `CicsRetrieve` is the outcome of EXEC CICS RETRIEVE INTO(MQTM). The caller passes MQTM-QNAME already extracted, or RESP/RESP2 for a failed retrieve. The services have no entry point that starts them (trigger monitor / listener); that is not built. |
| Configuration | `QueueNames` (`carddemo.mq.queues.*`) defaults to CARD.DEMO.REPLY.ACCT, CARD.DEMO.REPLY.DATE and CARD.DEMO.ERROR. `MqSettings` (`carddemo.mq.*`) holds: wait interval (5000 ms), time separator (`:`), runaway limit (100), and the RESP/RESP2 reported for an account-read failure (0/0). The in-memory adapter records the requested wait and does not sleep. |
| `EXEC CICS RETURN` | `8000-TERMINATION` throws an internal signal that unwinds to `run()`, as RETURN never comes back. `run()` then commits: a normal CICS task end takes an implicit syncpoint. |
| Endless termination | The legacy restarts 8000 after every close failure, with no limit. Java counts entries into 8000. Past `runawayTerminationLimit` it treats the task as a CICS runaway task: it backs out and returns `RUNAWAY_ABEND`. |
| Clock | `Codate01Service` takes a `Clock` (Spring: a Clock bean if one exists, else the system clock). The clock's zone stands for the CICS region's local time. Seconds are truncated, as FORMATTIME does. |
| Amounts | `Zoned.signed`: 12 digits, no point, sign overpunched on the last digit. Positive is `{ A-I` and negative is `} J-R`. These are the ASCII renderings of EBCDIC X'C0'-X'C9' / X'D0'-X'D9', the same as in `app/data/ASCII/acctdata.txt`. A Java string with these characters equals the legacy bytes after EBCDIC-to-ASCII conversion. Raw EBCDIC bytes are the adapter's job. |

## Suspected defects reproduced (not fixed)
| Rule | Behaviour kept |
|---|---|
| BR-COACCT01-001 | MQ-BUFFER is never cleared and MQ-DATA-LENGTH is ignored. A request shorter than 15 characters takes the missing function/key characters from the previous reply. Test: `INQA0000000001` sent after account 1's reply reads account 10. |
| BR-COACCT01-002 | `INVALID REQUEST PARAMETERS ACCT ID : <key>FUNCTION : <func>`, with no space before FUNCTION. Lower-case `inqa` is rejected. |
| BR-COACCT01-005 | Amounts are sent with an overpunched sign inside a message flagged as MQFMT-STRING. |
| BR-COACCT01-007 | Text cut to `ERROR WHILE READING ACCTF`. The file RESP/RESP2 go into the 2-/5-digit unsigned slots. The queue reported is the input queue. No reply is sent, and the program ends. |
| BR-COACCT01-009, BR-CODATE01-005 | Reply-to queue captured and ignored; replies go to the fixed queue. The reply descriptor still carries the request's ReplyToQ (one MQMD is shared). |
| BR-COACCT01-010, BR-CODATE01-006 | The reply reuses the request's MsgId as its own MsgId, and its CorrelId is the request's CorrelId (not the request MsgId). |
| BR-COACCT01-014 | Step name misspelt `CICS RETREIVE`. RESP2 is always shown as `00000000` (self-move at line 202). RESP is shown without its sign. CODATE01 (BR-CODATE01-010) spells `CICS RETRIEVE`. |
| BR-COACCT01-016, BR-CODATE01-012 | Codes are truncated to their low-order 2/5 digits and lose their sign. The error put reuses the current descriptor: after a failed reply put it carries the request's ids (tested); after a failed get it carries MQMI-NONE/MQCI-NONE. Fields not set on a path keep earlier values. For example, the retrieve-failure record shows the codes of the error-queue open. |
| BR-COACCT01-018, BR-CODATE01-014 | The open flags are never reset, and a close failure restarts 8000. This has two effects. (1) A failed reply-queue or error-queue close makes the next pass close the already-closed input queue again, which fails again. This loops until the runaway limit, and Java then backs out (tested). (2) An error-queue close failure puts an `MQCLOSE ERR` record that the backout then discards (tested). 5100 reports the input queue name. Input/reply close failures are never written anywhere. |
| BR-COACCT01-015, BR-CODATE01-011 | Flag names are crossed: the input queue sets REPLY-QUEUE-OPEN. The close logic is consistent. |
| BR-COACCT01-020, BR-CODATE01-016 | MQ-MSG-COUNT is incremented, uninitialised and never output. It is kept as an unused field. |
| BR-CODATE01-001 | The request is never examined. |

## Not reproducible: IBM MQ copybooks missing (CMQGMOV, CMQPMOV, CMQMDV, CMQODV, CMQV, CMQTML)
- Values of MQCC-*, MQRC-*, MQOO-*, MQGMO-*, MQPMO-*, MQCO-NONE, MQMI-NONE, MQCI-NONE, MQFMT-STRING, MQCCSI-Q-MGR. The in-memory adapter's codes are placeholders: success is 0/0; no message, bad handle and truncation are 9/90001-90003. The format is the symbolic `MQFMT-STRING`.
- MQTM layout (position and length of MQTM-QNAME). The caller supplies the name.
- Initial MQMD contents (CMQMDV defaults) for an error put before any get. These are modelled as `null`.
- Whether the queue manager keeps the supplied MsgId under MQPMO-DEFAULT-CONTEXT, and whether it writes a generated MsgId back into the shared MQMD.
- Behaviour of a request longer than 1000 bytes. The in-memory adapter fails the get and leaves the message on the queue, so the program writes `INP MQGET ERR:` and ends. The real outcome depends on MQGMO options.
- Character conversion (MQGMO-CONVERT) and the reply CCSID.
- The connection model (BR-COACCT01-019, BR-CODATE01-015): two zero handles and no MQCONN. The port hides the connection, so these rules are not annotated.

## Assumptions to confirm
1. A normal task end (EXEC CICS RETURN, also after a fatal error) commits the unit of work. So the failing request is consumed and the error record is delivered. A runaway or a Java exception backs out.
2. MQ-BUFFER has no VALUE clause. It is assumed to start as binary zeros (`\0`), which only matters for a short first request.
3. `WS-KEY > ZEROES` with non-digits in the key (BR-COACCT01-002 open question): non-digit characters count as zero, and a non-numeric key reads as not found. On the mainframe this depends on NUMPROC and may abend (S0C7/ASRA).
4. A database error during the account read has no CICS RESP/RESP2. The reported values come from `MqSettings` (default 0/0 -> `00`/`00000`).
5. FORMATTIME TIMESEP with no argument: `:` is assumed (configurable). The time zone is the clock's zone, standing for the region's local time. Neither is stated in the code (BR-CODATE01-002).
6. The CICS runaway limit (100 entries into 8000) stands for the time-based ICVR runaway detection.

## Catalog findings (rule text or citation wrong)
- BR-COACCT01-013 / BR-CODATE01-009: "The last message processed is not explicitly committed by the program; it relies on the transaction ending" is wrong. NO-MORE-MSGS is set only by a get that returns no message, so every processed message is followed by another 4000-MAIN-PROCESS pass, which starts with SYNCPOINT. Only the work of a fatal error path (the failing request's get and the error record) and a no-op final get depend on the task end.
- BR-COACCT01-015 open question cites line 244 for `SET REPLY-QUEUE-OPEN` and 278 for `SET RESP-QUEUE-OPEN`. The lines are 245 and 279. BR-CODATE01-011 cites 193 and 227; the lines are 194 and 228.
- BR-COACCT01-001 open question: a short request can take leftovers "from the previous reply or error". It can only be the previous reply (or the initial buffer). Every error-queue write is followed by 8000-TERMINATION, so no request is read after an error.
- BR-COACCT01-018 / BR-CODATE01-014 understate the loop. A reply-queue or error-queue close failure loops even if that close would succeed on retry, because the restart first re-closes the already-closed input queue.
- BR-CODATE01-001: "whatever its ... length" is not supported. A message longer than the 1000-byte buffer is not accepted by the get options shown (no accept-truncated option visible), and it would take the get-failure path (BR-CODATE01-008). This depends on the missing CMQ* values.

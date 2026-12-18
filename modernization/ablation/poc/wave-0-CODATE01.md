# Post-wave feedback and ablation: poc wave-0 (CODATE01)

Unit `date`, slice `dateinquiry`. Private build passed on the first full `mvn verify` (one Checkstyle unused-import fix in a test).

## What went wrong, and where the fix lives

| Problem seen in the wave | Fixed in (primitive / reference slice / check / rule) | Change |
|---|---|---|
| `shared.domain.ScreenDateTime` only offers CSDAT01Y's MM/DD/YY; CODATE01 formats MM-DD-YYYY via FORMATTIME, so the shared contract could not be reused | primitive candidate (below) | slice keeps `DateInquiryReplyText.mmDdYyyy` / `time` |
| FORMATTIME `TIMESEP` without an argument uses a CICS default the export does not state; nothing in the kit says how to treat a runtime default | skill (cobol-semantics: "runtime defaults not in the export become required configuration plus an OQ") | `DateInquirySettings.timeSeparator` has no default; OQ-6-2-DateInquiry |
| The application layer must be immutable (ArchUnit), but CODATE01 threads mutable WORKING-STORAGE (error area, descriptor, open flags) across paragraphs and through a re-entrant 8000-TERMINATION | reference slice: an online MQ/"run" shape is missing; settlement is request/reply only | `DateInquiryRunState` record with withers, returned from each paragraph method |
| `PERFORM 8000-TERMINATION` never returns (EXEC CICS RETURN), including when re-performed from a close failure | skill (cobol-semantics: "a PERFORM of a paragraph that ends with RETURN/GOBACK is a terminal; a re-PERFORM from inside it is a restart loop") | `DateInquiryTransaction.terminate` loop with restart |
| MQ completion/reason codes are needed in tests but their values are vendor codes (OQ-6-3) | reference slice / test convention | in-memory adapter takes the OK and no-message results from its caller; tests use synthetic codes |

## Primitive candidates

| Helper (slice class and method) | Same need in other units | Primitive to add or extend |
|---|---|---|
| `DateInquiryReplyText.mmDdYyyy` / `time(sep)` (FORMATTIME MMDDYYYY DATESEP, TIME TIMESEP) | any CICS program using FORMATTIME (e.g. `app/cbl/COBIL00C.cbl:256-261`) | `platform.cobol.CobolDates.formatTime(LocalDateTime, FormatTimeOptions)` |
| `DateInquiryReplyText.padToMessage` (MOVE into a fixed PIC X area: pad/cut) | COACCT01 reply buffer; any fixed text area | `platform.cobol` alphanumeric `moveTo(width)` |
| `DateInquiryErrorRecord` (MQ-ERR-DISPLAY layout and the 'MQOPEN/MQGET/MQPUT/MQCLOSE ERR' texts) | COACCT01 has the same MQ-ERR-DISPLAY block | not a primitive: each slice keeps its own copy because slices may not share; a `shared` contract only if the copybook-less layout is promoted by the foundation scope |
| Ports `DateInquiryQueues` + in-memory transport with syncpoint semantics | COACCT01 (unit acct) | a reference MQ request/reply slice in the seeded target |

## Ablation

| Rule or skill sentence | Did it change an agent's output this wave? | Decision: delete / promote to check (name it) / keep (why) |
|---|---|---|
| "Reproduce legacy behaviour exactly, including quirks and defects" (guardrails) | yes: RESP2 self-move, stale error fields, crossed close name, restart loop | keep |
| "Never invent vendor codes ... record an open question instead" (skill step 5) | yes: no MQCC/MQRC/RESP values anywhere; synthetic test codes, OQs | keep |
| "Clock values are passed in (ports), never read in domain/application" (brief) / ArchUnit `core_has_no_hidden_clock_or_randomness` | yes: `DateInquiryClock` port | keep the check; the sentence is redundant with it |
| "SpotBugs EI_EXPOSE_REP2 ... name port methods find/save/record" (skill step 10) | yes: port methods named `openForInput`, `receive`, `sendReply`, `close`; SpotBugs found 0 | keep (no check catches it before SpotBugs) |
| "jqwik properties take @Label" (skill step 11) | yes | delete: `TestConventionsTest` enforces it |
| "Keep the legacy order of operations" (java-target) | yes: open order error/input/output, commit before next read | keep |
| "WORKING-STORAGE constants become typed configuration with the same values" (java-target) | yes: `DateInquirySettings.legacy` | keep |
| "Name the COBOL intent of every rounding or truncation with CobolRounding" (java-target) | yes: code moves use `PicNumber.store(..., TRUNCATION)` | keep |
| "Layouts before logic ... RecordLayout" (skill step 3) | yes: MQ-ERR-DISPLAY as a `RecordLayout` | keep |
| "Batch entry points take the JCL's parameters" (java-target) | no (online program) | keep (batch units use it) |
| "Parameterised SQL only" (java-target) | no (no SQL) | keep |

Reviewed by: pending

# Post-wave feedback and ablation: 6-generate, scope poc, wave-0 (COACCT01)

Unit `acct`, package `com.carddemo.modernization.accountinquiry`, prefix `AcctInquiry`. Private build
`mvn -B verify` green on the first full run (130 tests, 42 of them this slice's), with no change to pom, checks or
other packages.

## What went wrong, and where the fix lives

| Problem seen in the wave | Fixed in (primitive / reference slice / check / rule) | Change |
|---|---|---|
| The shared `AcctDataStore` port has only `Optional` (found / NOTFND). It cannot report the CICS RESP/RESP2 that COACCT01 writes on any other response (`COACCT01.cbl:437-445`, BR-COACCT01-015), and `JdbcAcctDataStore` throws a plain `IllegalStateException` | shared scope (`shared/application/AcctDataStore.java`, `shared/adapter/jdbc/JdbcAcctDataStore.java`) | Proposed: a typed store failure carrying the response codes in `shared`. Until then the slice defines `AcctInquiryFileResponseException` and keeps the error fields unchanged when no codes are given (OQ-6-3-AcctInquiry) |
| Checkstyle `IllegalCatch` forbids `catch (RuntimeException)`, so "any other file response" can only catch the exception type the shared adapter happens to throw | shared port (above) | Same fix: a typed failure makes the catch exact |
| No reference slice for an MQ-triggered request/reply loop; `reference.settlement` is COMMAREA-shaped. The port shape (status with transport codes, receipt with a "no message" flag, unit of work in the in-memory adapter) was designed from `MIGRATION_NOTES.md` prose, and CODATE01 needs the same thing in parallel | reference slice | Promote one of the two MQ slices' port + in-memory transport into a `reference.messaging` slice after the wave |
| ArchUnit `domain_and_application_are_immutable` pushes the program's WORKING-STORAGE into one record with a "with" method per field (`AcctInquiryService.Run`, about 60 lines of boilerplate) | reference slice | Show the run-state record pattern in `reference.settlement` or the messaging reference so units stop reinventing it |
| Legacy recursion with no limit (8000-TERMINATION re-performed from a close failure, BR-COACCT01-020) cannot be reproduced literally | rule (MIGRATION_NOTES precedent OQ-6-2) | Bounded restarts as configuration, recorded as deviation OQ-6-4-AcctInquiry; needs a business decision |

## Primitive candidates

| Helper (slice class and method) | Same need in other units | Primitive to add or extend |
|---|---|---|
| `AcctInquiryMessageArea.fill(text)`: MOVE alphanumeric to PIC X(n), pad or cut | `transactiontype.domain.MessageArea`, CODATE01 reply area | `platform.cobol` text MOVE helper, e.g. `CobolText.move(String, int)` |
| `AcctInquiryReceiveBuffer.receive(payload)`: a read or STRING that overwrites only the left part of an area | `transactiontype.domain.MessageArea.string`, CODATE01 MQ-BUFFER | `CobolText.overlay(area, value)` |
| `AcctInquiryErrorRecord.digits(pic, value)`: a signed binary moved to an unsigned DISPLAY field, as text | CODATE01's identical MQ-ERR-DISPLAY, COTRT* edited SQLCODE | `PicNumber.displayText(BigDecimal)` (store and encode in one call) |
| `AcctInquiryRequest.isDigits`: a class test on a numeric field filled from raw bytes | any program reading PIC 9 from a message or screen | `ZonedDecimal.isValid(byte[], PicNumber, Convention)` (IF ... NUMERIC) |

## Ablation

| Rule or skill sentence | Did it change an agent's output this wave? | Decision: delete / promote to check (name it) / keep (why) |
|---|---|---|
| java-generation step 5 "never invent vendor codes (MQ reason codes, ...) — record an open question instead" | Yes: MQ codes are transport-supplied values, the in-memory adapter labels its own codes, and the store failure keeps the old fields rather than invent CICS RESP values | keep (no check can tell an invented constant from a real one) |
| java-generation step 3 "Layouts before logic ... Express each layout as a RecordLayout; never infer a width from sample data" | Yes: WS-ACCT-RESPONSE and MQ-ERR-DISPLAY are `RecordLayout`s with offsets from the PICs | keep |
| cobol-semantics "Zoned signs differ by platform ... pick the ZonedDecimal.Convention the golden files use" | Yes: chose ASCII_OVERPUNCH from the shared data mapping (no golden for MQ) | keep |
| java-target "WORKING-STORAGE constants become typed configuration with the same values" | Yes: `AcctInquirySettings.legacy()` | keep |
| java-target "Keep the legacy order of operations" | Yes: error queue opened before the trigger is used; SYNCPOINT before each next read | keep |
| java-target "Name the COBOL intent of every rounding or truncation with CobolRounding" | Yes: every MOVE uses `TRUNCATION` | keep (ArchUnit only bans RoundingMode, not a missing intent) |
| java-generation step 9 "Parallel units share primitives, not edits ... list it as a primitive candidate" | Yes: four helpers kept in the slice (table above) | keep |
| java-generation step 10 "SpotBugs EI_EXPOSE_REP2 ... name port methods as the reference slices do" | Partly: the console port method is named `record`; SpotBugs found nothing | keep for one more wave, then delete if no unit hits it |
| java-generation step 11 "jqwik properties take @Label, never @DisplayName" | No, `TestConventionsTest` already enforces it | delete (already a check) |
| java-generation step 4 "Online: reference.settlement (COMMAREA request/reply ...)" | Little: the MQ loop is not COMMAREA-shaped | keep, and add a messaging reference (above) |
| java-generation step 7 "Verify ... tools/parity_run.py" | No: COACCT01 is not measured (no CICS/MQ runtime, HARNESS.md) | keep (applies to measured programs) |
| java-generation step 6 "State-heavy logic gets properties" | No: not posting, settlement, restart or allocation; properties were declared for the message layouts instead | keep |
| guardrails "Behaviour parity first ... including quirks and defects" | Yes: 14 reproduced defects listed in the unit notes | keep |

Reviewed by: pending

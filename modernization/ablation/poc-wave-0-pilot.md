# Post-wave feedback and ablation: poc wave-0 pilot (COBTUPDT)

Filled in after the pilot slice. A failure is fixed where the next wave will learn it: in a primitive, a reference
slice or a check, not only in the pull request that hit it.

## What went wrong, and where the fix lives

| Problem seen in the wave | Fixed in (primitive / reference slice / check / rule) | Change |
|---|---|---|
| SpotBugs EI_EXPOSE_REP2 on a port whose methods are named `insert`/`update`/`delete` (SpotBugs treats such interfaces as mutable); `reference.settlement` ports use `find`/`save` and never hit it | not fixed in the kit (agent may not patch it); worked round by naming the port methods `executeInsert`/`executeUpdate`/`executeDelete` | proposal: say in the settlement slice's port Javadoc that SpotBugs reads `add*/insert*/update*/delete*/remove*/set*` names as mutators |
| SpotBugs EI_EXPOSE_REP2 on an injected `JdbcTemplate` | shared `JdbcAccountStore` takes a `DataSource` and builds its template | proposal: a JDBC adapter in a reference slice (both slices are in-memory or file only) |
| Phase 3 rules said an error leaves RC 4; the golden showed later SQL resets RETURN-CODE | rule BR-COBTUPDT-012 added, BR-COBTUPDT-010 amended, phase 3 re-gated and re-approved | proposal for `cobol-semantics.md`: "every CALL, including precompiler-generated EXEC SQL and EXEC CICS stubs, overwrites RETURN-CODE" |
| No primitive for the Db2 unit of work under DSN RUN (statement savepoint, commit at normal end) | written in the slice (`JdbcTransactionTypeTable`) | proposal: a `platform` JDBC helper with the savepoint pattern and its test |
| Batch exit code: the seeded application never ended the JVM with a step return code | `ModernizationApplication` exits with `SpringApplication.exit` when `--job=` is given | proposal: seed this in the target project; `LateFeeJob` has no return code |
| No measured case covers BR-COBTUPDT-007/008 (they need a Db2 SQLCODE) | domain unit tests (`MaintenanceRulesTest`) | a Db2 golden would replace them |

## Ablation

| Rule or skill sentence | Did it change an agent's output this wave? | Decision |
|---|---|---|
| java-target: "Keep the legacy order of operations" | yes: use case keeps file order and statement order (echo, route, SQL, message) | keep (golden replay enforces it for measured cases only) |
| java-target: "Name the COBOL intent of every rounding ... ON SIZE ERROR" | yes: `JdbcAccountStore` uses `storeOnSizeError(..., PROHIBITED)` | keep; ArchUnit already blocks raw RoundingMode, the sentence adds the size-error half |
| java-target: "Batch entry points take the JCL's parameters" | yes: `--input`, `--systsprt` named after the DD names | keep |
| java-target: "WORKING-STORAGE constants become typed configuration" | no (COBTUPDT has no rates or limits) | keep until a wave without constants twice in a row |
| java-target: "A missing or wrong primitive is fixed in platform.cobol" | no (EditedPicture `----9` and RecordFiles were enough) | keep |
| java-target: "Parameterised SQL only; no PII in logs" | yes: PreparedStatement only | promote to check: a Checkstyle regexp on `Statement.execute*(` with string concatenation |
| guardrails: "Evidence or it didn't happen ... file:line" | yes: every quirk in MIGRATION_NOTES.md cites a line | keep |
| guardrails: "Generic names" | no | keep |
| skill: "Test values come from the export with a citation; never invent vendor codes" | yes: -803 not used, -532 cited, duplicate key left as open question | keep: no check can tell an invented code from a cited one |
| skill: "Refactor only after green" | no (written green first time) | delete candidate after wave 1 |

Reviewed by: (awaiting human review — Vinny Thanh, repo owner)

# Post-wave feedback and ablation: poc wave-2 (COTRTLIC)

Filled in after each wave (the pilot slice first). A failure is fixed where the next wave will
learn it: in a primitive, a reference slice or a check, not only in the pull request that hit it.

## What went wrong, and where the fix lives

| Problem seen in the wave | Fixed in (primitive / reference slice / check / rule) | Change |
|---|---|---|
| SpotBugs EI_EXPOSE_REP2 on the use case constructor because the store port had a method named `erase` (SpotBugs treats `set`/`put`/`add`/`insert`/`delete`/`remove`/`erase`/`clear`/`push`/`pop`/`write`/`append`/`replace` prefixes as mutators) | skill (java-generation step 4: list the prefixes, not only "avoid mutator-looking names") | port method renamed `discard` |
| Checkstyle IllegalCatch forbids `catch (RuntimeException)`, but a CICS facade must back out the unit of work when the task fails | reference slice: `reference.settlement` has no unit-of-work facade to copy; add one (commit on normal end, rollback in `finally` when no reply) | `TypeListCicsFacade.converse` uses a `finally` guard |
| INITIALIZE turns 88-levels on LOW-VALUES into spaces, so a two-state Java boolean gives wrong answers for "NO" flags (PF10 confirmation) | references/cobol-semantics.md (state the three-state consequence of INITIALIZE for LOW-VALUES 88s) | slice enum `TypeListFlag` |
| 2500-SETUP-MESSAGE runs after the page arithmetic, so a successful PF7 onto page 1 shows 'No previous pages to display'; the catalog did not name it | rule (BR-COTRTLIC-020/024 open question) | reproduced, recorded in the notes |
| Online programs have no parity measurement (HARNESS.md), so screen behaviour is pinned only by unit tests written from the source | harness | no change this wave; screen captures from the mainframe would make the tests evidence |
| No test database in the build (no H2/Testcontainers), so the JDBC SQL could only be checked by hand against a local PostgreSQL | check (an opt-in integration profile against the Flyway schema) | not added; manual check recorded in the notes |

## Primitive candidates

Helpers a unit kept in its slice because parallel units must not add `platform.cobol` classes.
After the wave, add each one once (with its test) and move the slices onto it.

| Helper (slice class and method) | Same need in other units | Primitive to add or extend |
|---|---|---|
| `TypeListMessageArea.db2` / `move` / `moveIfOff` (9999-FORMAT-DB2-MESSAGE: STRING into a not-cleared 800-byte area, MOVE to a 75-byte field, first-wins vs last-wins) | COTRTUPC, COBTUPDT (`MessageArea.string`) | platform.cobol: an alphanumeric area with STRING ... DELIMITED BY SIZE; a shared Db2 message formatter for CSDB2RPY |
| `TypeListText` (pad, LOW-VALUES, TRIM spaces only, UPPER-CASE a-z, numeric test, INSPECT TALLYING) | every online slice | platform.cobol: `Alphanumeric` helpers with the intrinsic-function semantics |
| `TypeListFlag` (LOW-VALUES / SPACES / value) | every program that INITIALIZEs 88-levels on LOW-VALUES | platform.cobol: a three-state flag |
| `TypeListAttribute`, `TypeListColor`, `TypeListMapField`, `TypeListScreen.cursorField` (DFHBMSCA values, MOVE -1 TO ...L, IC field) | every BMS screen | shared.domain or platform: BMS field attribute/colour enums and symbolic-cursor resolution |
| `TypeListAid.of` (YYYY-STORE-PFKEY: PF13-24 to PF1-12) | every CICS screen using CSSTRPFY | shared.domain: the CSSTRPFY mapping |
| `TypeListUnitOfWork` + `TypeListCicsFacade` (task = unit of work, SYNCPOINT = commit, abend = rollback) | COTRTUPC and any Db2 online program | reference slice: an online Db2 facade |
| `JdbcTypeListStore` savepoint per statement + SQLSTATE 23503 to -532 | COTRTUPC, COBTUPDT | platform or shared adapter: a statement runner with savepoints and a SQLSTATE-to-SQLCODE table per program |

## Ablation

Every instruction in `.cursor/rules` and the skill read this wave. Remove it for the next wave
unless it caught something a check cannot. Prose that a check can enforce becomes the check.

| Rule or skill sentence | Did it change an agent's output this wave? | Decision: delete / promote to check (name it) / keep (why) |
|---|---|---|
| "Reproduce legacy behaviour exactly, including quirks and defects" (00-modernization-guardrails) | yes: 17 defects reproduced (selection kept on filter change, confirmation bypass, page wrap, short previous page, padded update, common area wiped, and others) | keep |
| "Follow PERFORM ... THRU, GO TO and fall-through literally" (cobol-reading) | yes: the PF10 update WHEN falls out of the EVALUATE (854-868); the empty PF7 WHEN (721) falls into the next one | keep |
| "Every claim about legacy behaviour cites file:line" (00-modernization-guardrails) | yes: comments and notes cite COTRTLIC.cbl lines | keep |
| "Parameterised SQL only; no PII in logs" (java-target) | yes: every SQL value is a bind parameter, including the LIKE pattern | promote to check (a SpotBugs/ArchUnit rule against string-built SQL in adapters) |
| "WORKING-STORAGE constants become typed configuration with the same values" (java-target) | no: the catalog marks BR-029..034 as configuration candidates, kept as named constants | keep, but say who decides when a candidate becomes configuration |
| "Copy a reference slice ... Online: reference.settlement" (java-generation step 4) | partly: the COMMAREA request/reply shape was copied; the settlement slice has no Db2 unit of work or BMS screen | keep, add an online Db2 + BMS reference |
| "`@BusinessRule` on each implementing method; at least one test names the id" (java-generation step 5, traceability) | no: the gate `tools/trace_check.py --code` enforces it | delete the prose, the check covers it |
| "Parallel units share primitives, not edits" (java-generation step 9) | yes: helpers kept in the slice and listed above | keep |
| "Exact decimals, no warning suppressions, layered architecture" (00-modernization-guardrails) | no: the build enforces it (Checkstyle, SpotBugs, ArchUnit, -Werror) | delete the prose, keep the checks |
| "Never edit an applied migration" (postgres-target) | no: no schema change needed | keep (protects other units) |

Reviewed by: pending

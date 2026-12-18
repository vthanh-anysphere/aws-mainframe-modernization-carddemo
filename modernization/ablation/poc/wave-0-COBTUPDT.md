# Post-wave feedback and ablation: poc wave-0 (COBTUPDT)

## What went wrong, and where the fix lives

| Problem seen in the wave | Fixed in (primitive / reference slice / check / rule) | Change |
|---|---|---|
| ArchUnit rejected a static `Map` of SQLSTATE to SQLCODE (static state) and `Map.of` (undefined iteration order) | reference slice: a JDBC adapter maps SQLSTATE with a `switch` | `JdbcTransactionTypeStore.db2Sqlcode` |
| `ZonedDecimal.Convention.ASCII` does not exist; the ASCII convention is `ASCII_OVERPUNCH` | skill (name the enum constants in the primitives table) | slice uses ASCII_OVERPUNCH |
| ocesql returns SQLCODE 0 for a no-row UPDATE/DELETE and -403/-400 on errors (not Db2's +100/-803/-532), so the harness cannot measure those paths | harness (HARNESS.md probe table), parity exceptions | 7 cases not measured, excepted with a signed approval |

## Primitive candidates

| Helper (slice class and method) | Same need in other units | Primitive to add or extend |
|---|---|---|
| MessageArea.string (STRING into a reused area without clearing it) | COTRTUPC, COTRTLIC message areas | platform.cobol: an alphanumeric area with STRING ... DELIMITED BY SIZE semantics |

## Ablation

| Rule or skill sentence | Did it change an agent's output this wave? | Decision: delete / promote to check (name it) / keep (why) |
|---|---|---|
| "Suspected legacy defects are reproduced, recorded with file:line" | yes: BR-COBTUPDT-011/012 reproduced | keep |
| "Keep the legacy order of operations" | yes: DISPLAY PROCESSING before the SQL | keep |

Reviewed by: pending (Vinny Thanh, repo owner)

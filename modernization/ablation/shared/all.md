# Post-wave feedback and ablation: shared (unit all)

## What went wrong, and where the fix lives

| Problem seen in the wave | Fixed in (primitive / reference slice / check / rule) | Change |
|---|---|---|
| Checkstyle NoFloatingPointLiteral flagged the format string `"%02d"` as a double literal | check (kit: the Checkstyle regex should skip string literals) | the slice pads with a helper instead of String.format; reported as a kit finding |
| CSMSG01Y VALUE literals are 49 characters in PIC X(50) fields | reference slice (literal constants are padded to their PIC width) | constants store the padded value; SharedContractsTest asserts every width |

## Primitive candidates

| Helper (slice class and method) | Same need in other units | Primitive to add or extend |
|---|---|---|
| ScreenDateTime.two (zero-padded two-digit field) | CODATE01 and both CICS screens format dates and times | platform.cobol: a PIC 9(2) display helper |

## Ablation

| Rule or skill sentence | Did it change an agent's output this wave? | Decision: delete / promote to check (name it) / keep (why) |
|---|---|---|
| "Layouts before logic ... never infer a width from sample data when a PIC states it" | yes: the PIC X(50) padding was found from the copybook | keep |

Reviewed by: pending (Vinny Thanh, repo owner)

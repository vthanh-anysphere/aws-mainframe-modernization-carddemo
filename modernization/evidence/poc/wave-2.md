# Evidence: poc wave-2 (COTRTLIC, transaction type list screen)

Written before any wave-2 code. The reviewer accepts the change on these artifacts, not on the diff.

| Kind | Artifact | What it must show |
|---|---|---|
| parity-diff | modernization/parity/poc/report.md | poc-cotrtlic-list-page listed as not measured (no CICS runtime); no measured case regresses |
| rule-traceability | modernization/rules/poc/TRACEABILITY.md | BR-COTRTLIC-001..043 each cited in main code (@BusinessRule) and in a test |
| edge-case-summary | migrated/src/test/java/com/example/carddemo/poc/typelist | paging forward and back at the first and last page, filters by type code and description, row selection edits (one selection, invalid action code), delete blocked by category rows |
| guardrail-scan | modernization/parity/poc/guardrail-scan.json | no suppression, build bypass or floating point in migrated/ |

No posting, settlement, restart or allocation logic, so no statechart or property tests are declared.

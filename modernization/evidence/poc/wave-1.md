# Evidence: poc wave-1 (COTRTUPC, transaction type update screen)

Written before any wave-1 code. The reviewer accepts the change on these artifacts, not on the diff.

| Kind | Artifact | What it must show |
|---|---|---|
| parity-diff | modernization/parity/poc/report.md | poc-cotrtupc-update listed as not measured (no CICS runtime); no measured case regresses |
| rule-traceability | modernization/rules/poc/TRACEABILITY.md | BR-COTRTUPC-001..045 each cited in main code (@BusinessRule) and in a test |
| edge-case-summary | migrated/src/test/java/com/example/carddemo/poc/typeupdate | screen edits from the rule catalog: blank and non-numeric type code, blank description, unchanged data, PF-key routing, delete blocked by category rows (-532, COTRTUPC.cbl:1638), row not found (+100) |
| guardrail-scan | modernization/parity/poc/guardrail-scan.json | no suppression, build bypass or floating point in migrated/ |

COTRTUPC is a pseudo-conversational screen with a small state machine (show, edit, confirm, saved/deleted); its
states are tested through the request/reply use case like reference.settlement. No posting, settlement, restart or
allocation logic, so no statechart or property tests are declared.

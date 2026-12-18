# Evidence: poc wave-0 (COBTUPDT pilot, COACCT01, CODATE01)

Written before any wave-0 code. The reviewer accepts the change on these artifacts, not on the diff.

| Kind | Artifact | What it must show |
|---|---|---|
| parity-diff | modernization/parity/poc/report.md | the 8 measured COBTUPDT cases (poc-cobtupdt-add, -update, -delete, -comment-invalid, -error-then-sql, -unvalidated-code, -empty, -mixed) byte-identical in SYSTSPRT.txt, TRANSACTION_TYPE.dat and RETURN-CODE.txt; diffs/ empty for them. The 6 not-measured COBTUPDT cases and the COACCT01/CODATE01 cases are listed as not measured. |
| rule-traceability | modernization/rules/poc/TRACEABILITY.md | BR-COBTUPDT-001..012, BR-COACCT01-001..015 and BR-CODATE01-001..011 each cited in main code (@BusinessRule) and in a test |
| edge-case-summary | migrated/src/test/java/com/example/carddemo/poc/maintenance/adapter/batch/TransactionTypeMaintenanceJobTest.java | input edge cases from the golden cases: comment line, lower-case and blank action, blank and letter type codes, full-width and 1-character descriptions, empty file, RC 4 vs RC 0 after a later SQL statement |
| guardrail-scan | modernization/parity/poc/guardrail-scan.json | no suppression, build bypass or floating point in migrated/ |

No posting, settlement, restart or allocation logic in this wave, so no statechart or property tests are declared:
COBTUPDT maintains a reference table row by row; COACCT01 and CODATE01 are request/reply inquiries.

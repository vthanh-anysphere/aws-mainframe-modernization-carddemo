# Evidence: 6-generate, scope poc, wave-0 (COBTUPDT)

Written before any code. The reviewer accepts the change on these artifacts, not on the diff.
`tools/evidence_check.py` checks the declaration (phase 6 gate) and that every artifact exists (phase 7 gate, CI).

| Kind | Artifact | What it must show |
|---|---|---|
| parity-diff | modernization/parity/poc/report.md | byte-identical SYSTSPRT, RETURN-CODE and TRANSACTION_TYPE unload for the 10 measured cases poc-cobtupdt-{add, update, add-then-delete, comments, empty-input, invalid-action-last, blank-action, lowercase-action, unvalidated-fields, mixed}; expected diff artifacts: none. The 7 unmeasured COBTUPDT cases are parity exceptions (HARNESS.md probe table) |
| rule-traceability | modernization/rules/poc/TRACEABILITY.md | BR-COBTUPDT-001 to BR-COBTUPDT-018, each cited in main code and in a test |
| property-tests | migrated/src/test/java/com/carddemo/modernization/transactiontype/domain/MessageAreaPropertyTest.java | the 80-byte message area keeps the previous message's tail (BR-COBTUPDT-011) for any pair of messages |
| edge-case-summary | migrated/MIGRATION_NOTES.md | OQ-6-1 (SQLSTATE to SQLCODE only where the legacy names it), OQ-6-2 (open failure stops instead of looping), reproduced defects |

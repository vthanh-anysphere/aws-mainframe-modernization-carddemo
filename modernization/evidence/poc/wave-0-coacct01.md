# Evidence: 6-generate, scope poc, wave-0 (COACCT01)

Written before any code. The reviewer accepts the change on these artifacts, not on the diff.
`tools/evidence_check.py` checks the declaration (phase 6 gate) and that every artifact exists (phase 7 gate, CI).

| Kind | Artifact | What it must show |
|---|---|---|
| rule-traceability | modernization/rules/poc/TRACEABILITY.md | BR-COACCT01-001 to BR-COACCT01-022, each cited in main code and in a test |
| parity-diff | modernization/parity/poc/report.md | no measured cases for this program: online programs are not measured (CICS/MQ), see modernization/parity/poc/HARNESS.md (case poc-coacct01-account-inquiry, not measured) |
| property-tests | migrated/src/test/java/com/carddemo/modernization/accountinquiry/domain/AcctInquiryMessagePropertyTest.java | every reply and error record is exactly 1,000 bytes (BR-COACCT01-018); the found reply is the 252-byte labelled layout and its amounts decode back to the account record's values (BR-COACCT01-013); error-record codes keep only the low-order 2/5 digits without sign (BR-COACCT01-019); a short request is laid over the previous buffer contents (BR-COACCT01-009) |
| edge-case-summary | migrated/MIGRATION_NOTES.md | the COACCT01 open questions OQ-6-n-AcctInquiry (non-numeric account number, uninitialised receive buffer, store-failure response codes, MQ codes from the transport) and the reproduced defects (RESP2 never reported, truncated 'ERROR WHILE READING ACCTF', reply-queue close reports the request queue name, close-failure recursion) |

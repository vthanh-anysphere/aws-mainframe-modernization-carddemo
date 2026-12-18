# Evidence: 6-generate, scope poc, wave-0 (CODATE01)

Written before any code. The reviewer accepts the change on these artifacts, not on the diff.
`tools/evidence_check.py` checks the declaration (phase 6 gate) and that every artifact exists (phase 7 gate, CI).

| Kind | Artifact | What it must show |
|---|---|---|
| rule-traceability | modernization/rules/poc/TRACEABILITY.md | BR-CODATE01-001 to BR-CODATE01-017, each cited in main code and in a test |
| parity-diff | modernization/parity/poc/report.md | no measured cases for this program: online programs are not measured (CICS/MQ), see modernization/parity/poc/HARNESS.md (`poc-codate01-date-inquiry` not measured) |
| property-tests | migrated/src/test/java/com/carddemo/modernization/dateinquiry/domain/DateInquiryTextPropertyTest.java | for any clock value the reply is 'SYSTEM DATE : ' + MM-DD-YYYY + 'SYSTEM TIME : ' + HH<sep>MM<sep>SS padded with spaces to exactly 1,000 bytes (BR-CODATE01-010/011/014); for any completion/reason code the error record is 113 characters with the fixed column layout, keeping only the low-order 2/5 unsigned digits, padded to 1,000 bytes (BR-CODATE01-015); the trigger-failure text is always 25 characters ending in '00000000END' (BR-CODATE01-002) |
| edge-case-summary | migrated/src/test/java/com/carddemo/modernization/dateinquiry/application/DateInquiryTransactionTest.java | in-memory MQ adapter runs of every path: no message on first read (no commit), N requests (commit before each next read), trigger failure, each open failure, read failure, reply failure, error-write failure, close failures restarting shutdown, stale error-record fields and message ids |

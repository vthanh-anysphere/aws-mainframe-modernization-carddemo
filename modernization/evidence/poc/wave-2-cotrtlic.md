# Evidence: 6-generate, scope poc, wave-2 (COTRTLIC)

Written before any code. The reviewer accepts the change on these artifacts, not on the diff.
`tools/evidence_check.py` checks the declaration (phase 6 gate) and that every artifact exists (phase 7 gate, CI).

| Kind | Artifact | What it must show |
|---|---|---|
| rule-traceability | modernization/rules/poc/TRACEABILITY.md | BR-COTRTLIC-001 to BR-COTRTLIC-034, each cited in main code and in a test |
| parity-diff | modernization/parity/poc/report.md | no measured cases for this program: online programs are not measured (CICS/MQ), see modernization/parity/poc/HARNESS.md |
| property-tests | migrated/src/test/java/com/carddemo/modernization/transactiontypelist/application/TypeListPropertyTest.java | the page number stays one digit under any PF7/PF8 sequence and wraps 9 to 0 (BR-COTRTLIC-021); the error line is always 75 characters (78 on the map) and the information line 45, centred (BR-COTRTLIC-024); the action count is 7 minus the blank selections and the row acted on is the lowest D/U row (BR-COTRTLIC-010); a row is deleted or updated only on PF10 when the incoming COMMAREA had a delete or update pending (BR-COTRTLIC-013, 016, 018); every screen keeps 7 rows in the COMMAREA (BR-COTRTLIC-027, 029) |
| edge-case-summary | migrated/MIGRATION_NOTES.md | the COTRTLIC open questions OQ-6-n-TypeList (string collation of TR_TYPE in PostgreSQL vs EBCDIC, LIKE escape, DSNTIAC text, unmapped SQLSTATEs incl. -911, program area missing on XCTL entry, BMS cursor resolution) and the reproduced defects (selection not cleared on filter change, confirmation bypass, page number wrap and unsigned underflow, short previous page reported as a fetch error, count failure shown as 'No Records found', update stored padded to 50, common area wiped after delete) |

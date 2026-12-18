# Evidence: 6-generate, scope shared (unit all)

Written before any code. The reviewer accepts the change on these artifacts, not on the diff.
`tools/evidence_check.py` checks the declaration (phase 6 gate) and that every artifact exists (phase 7 gate, CI).

The shared scope has no business rules (no phase 3). Its contracts are the copybooks the poc programs consume:
CVACT01Y (account record and keyed read), COCOM01Y (COMMAREA), COTTL01Y and CSMSG01Y (literal screen text),
CSMSG02Y (abend data), CSDAT01Y (date and time display forms). Layouts follow modernization/data/shared/DATA_MAPPING.md.

| Kind | Artifact | What it must show |
|---|---|---|
| property-tests | migrated/src/test/java/com/carddemo/modernization/shared/domain/SharedContractsTest.java | literal widths equal the PIC widths (a shorter VALUE is padded), INITIALIZE gives spaces and zeros, date and time fields are two-digit |
| guardrail-scan | migrated/MIGRATION_NOTES.md | no secrets or credentials in the shared adapter: the JDBC account store takes url, user and password from configuration |

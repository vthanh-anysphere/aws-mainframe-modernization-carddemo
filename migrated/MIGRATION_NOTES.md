# Migration notes

Decisions, suspected legacy defects (flagged, not fixed) and treatments for products below deep kit support. Rule ids refer to `modernization/rules/programs/<PROGRAM>.json`.

## Scope `shared` (foundation)
- Package `com.example.modernization.shared`.
- `record.AccountRecord`: CVACT01Y (`app/cpy/CVACT01Y.cpy:4-18`). It decodes the 300-byte fixed record with the copybook byte offsets, uses `BigDecimal` scale 2 for every `S9(10)V99`, and leaves the dates as text (phase 4 decision).
- `record.CardDemoCommarea`: COCOM01Y. It is mutable because the legacy programs update the COMMAREA field by field across XCTL.
- `record.ScreenText`: COTTL01Y titles and CSMSG01Y messages, with their exact padding.
- `cobol.Pic`: PIC X padding and truncation, unsigned PIC 9 truncation, and the zoned-decimal overpunch codec (`{`, `A`-`I`, `}`, `J`-`R`).
- `account.AccountRepository`: a read-only port to the account master. ACCTDATA stays the legacy system of record (`scopes/poc/SCOPE.md`). `JdbcAccountRepository` reads the `account` table from Flyway V1. In a live coexistence setup, an adapter to the VSAM file through the legacy bridge would replace it.
- Not generated: Java types for owned copybooks whose stores are in no scope yet (CVACT03Y, CVCUS01Y, CVTRA05Y, CIPAUDTY, CIPAUSMY), and for the IMS plumbing (IMSFUNCS, PAUTBPCB). Procedure copybooks (CSSETATY, CSSTRPFY, CSUTLDWY) are realised inside the programs that copy them.
- Configuration: the datasource comes from environment variables. No credential is stored in the repository.

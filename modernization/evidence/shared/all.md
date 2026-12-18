# Evidence: shared contracts (foundation scope, phase 6)

Written after the shared code, not before it (see Round 5 notes). The reviewer accepts the change on these artifacts, not on the diff.

| Kind | Artifact | What it must show |
|---|---|---|
| edge-case-summary | migrated/src/test/java/com/example/carddemo/shared/adapter/record/CopybookLayoutsTest.java | CVACT01Y is 300 bytes and COCOM01Y 160; the first exported account record (app/data/ASCII/acctdata.txt) reads with overpunched signs and writes back byte-identical |
| guardrail-scan | modernization/parity/shared/guardrail-scan.json | no suppression, build bypass or floating point in migrated/ |

The shared scope owns no programs, so it has no rules to trace and no parity cases of its own.

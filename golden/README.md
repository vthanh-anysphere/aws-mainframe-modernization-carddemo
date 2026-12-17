# Golden outputs

Written only by `bin/run-legacy.sh` from real legacy runs (GnuCOBOL), one directory per case (`<scope>-<case>/`).
Never edited by hand and never generated from the migrated Java.

Scope `poc` has no golden case: every program in it needs Db2, CICS or IBM MQ, which cannot run on this VM.
See `modernization/parity/poc/HARNESS.md` and `modernization/parity/poc/cases.json`.

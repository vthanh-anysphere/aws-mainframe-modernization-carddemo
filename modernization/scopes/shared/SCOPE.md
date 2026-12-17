# Scope: shared - Shared contracts

**Status: PROPOSED.** `tools/scope.py check` (the scope definition gate) passes when every boundary item below has an allowed decision. The architecture lead then approves the scope definition; agents never approve.

The closure (programs, entry points, copybooks, data stores) is generated in `BOUNDARY.md` next to this file. Don't copy it here; change the seeds in `../shared.json` to change it.

**Track:** full scope (phases 3 to 8, ending with the cutover runbook). A proof of concept (`"poc": true` in `../shared.json`, set with `define --poc`) stops after phase 7 (parity) and has no phase 8 cutover runbook. A full scope runs through phase 8: the change board approves its runbook and going live stays a human decision. `tools/scope.py promote shared` turns a POC into a full scope and re-opens phase 8; the approvals of phases 3 to 7 stay.

## Why this scope
- Business value and risk: the foundation scope owns the copybooks and stores that the POC shares with the rest of CardDemo. Of the 20 copybooks, 13 are used by `poc` (COCOM01Y, COTTL01Y, CSDAT01Y, CSMSG01Y, CSMSG02Y, CSSETATY, CSSTRPFY, CSUSR01Y, CSUTLDWY, CVACT01Y, CVACT02Y, CVCRD01Y, DCLTRTYP) and 7 are system shared contracts from phase 2. The one shared store is ACCTDATA. Settling these in phase 4 before the POC's phase 6 keeps the Java records and tables consistent with later scopes. DCLTRTYP is used only by POC programs; it sits here because phase 2 lists it among `shared_contracts` (used by 3 or more programs).
- Testable end to end because: the foundation has no programs. It is proven by the phase 4 mapping (Flyway SQL applied to a real PostgreSQL 16) and the phase 6 build. The POC exercises its records.
- Parity cases (batch jobs and online request/response pairs): none of its own. Its contracts are exercised through the `poc-*` cases.
- Track note: the template text above says "full scope (phases 3 to 8)". For the foundation scope the runner only runs phases 4 and 6.

## Boundary decisions
_One row per item in `BOUNDARY.md`. Decision is one of the allowed words for its kind, optionally followed by a short note. Expanding the scope instead is a change of seeds, not a decision._

| Kind | Allowed decisions | Meaning |
|---|---|---|
| navigation | `facade`, `disable` | The facade routes the XCTL target to the legacy program, or the option is unavailable in the migrated screens (as a legacy INQUIRE PROGRAM fallback does). |
| call | `bridge` | The migrated program calls the excluded legacy program through an adapter. |
| data | `legacy-system-of-record`, `migrate-with-sync-back` | Default: the legacy store stays the system of record and migrated code reads and writes it through a bridge until its owner cuts over. Or the store moves with the scope and changes sync back to legacy. |
| lineage-out | `feed-legacy`, `legacy-job-unchanged` | The migrated scope keeps producing the dataset the legacy job reads, in the same format (parity-tested), or the legacy job keeps running against the legacy store. |
| lineage-in | `legacy-job-unchanged`, `sync-into-scope` | Legacy data keeps arriving through the legacy job, or it is synced into the migrated store. |
| job | `split-job`, `keep-job-on-legacy` | The job is split so the scope's steps run migrated, or the whole job stays on legacy for now. |

| Item | Kind | Default | Decision | Evidence / notes |
|---|---|---|---|---|
| _(no boundary items)_ | | | | |

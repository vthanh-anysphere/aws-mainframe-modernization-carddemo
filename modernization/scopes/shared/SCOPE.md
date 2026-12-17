# Scope: shared - Shared contracts

**Status: PROPOSED.** `tools/scope.py check` (the scope definition gate) passes when every boundary item below has an allowed decision. The architecture lead then approves the scope definition; agents never approve.

The closure (programs, entry points, copybooks, data stores) is generated in `BOUNDARY.md` next to this file. Don't copy it here; change the seeds in `../shared.json` to change it.

**Track:** foundation scope (phases 4 and 6 only: it maps and generates the shared copybooks and data stores the business scopes use). `tools/scope.py` keeps this line current. A business scope is a full scope (phases 3 to 8; the change board approves its runbook and going live stays a human decision) or a proof of concept (`"poc": true` in `../shared.json`, set with `define --poc`; phases 3 to 7, no cutover runbook). `tools/scope.py promote shared` turns a POC into a full scope and re-opens phase 8; the approvals of phases 3 to 7 stay. The foundation scope `shared` runs phases 4 and 6 only.

## Why this scope
- Business value and risk: the kit requires a foundation scope; it owns the copybooks and data stores the POC shares with the rest of CardDemo. For this POC only the contracts the poc programs use are mapped and generated (COCOM01Y, COTTL01Y, CSDAT01Y, CSMSG01Y, CSMSG02Y, CSSETATY, CSSTRPFY, CSUSR01Y, CSUTLDWY, CVACT01Y, CVACT02Y, CVCRD01Y, DCLTRTYP and the ACCTDATA store). The "system shared contract" rows used by no scope yet (CIPAUDTY, CIPAUSMY, CVACT03Y, CVCUS01Y, CVTRA05Y, IMSFUNCS, PAUTBPCB) are deferred until a scope uses them.
- Testable end to end because: the foundation has no entry points of its own; its records are proved through the poc tests (round-trip of fixed-width layouts, Flyway migration applied to PostgreSQL 16).
- Parity cases (batch jobs and online request/response pairs): none of its own; DCLTRTYP / TRANSACTION_TYPE is exercised by the poc COBTUPDT cases.

## Boundary decisions
_One row per item in `BOUNDARY.md`; `tools/scope.py close` adds a row for each new item. Decision is one of the allowed words for its kind, optionally followed by a short note (`facade: routed by the menu bridge`, `facade - note` and `facade (note)` all work). Expanding the scope instead is a change of seeds, not a decision._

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

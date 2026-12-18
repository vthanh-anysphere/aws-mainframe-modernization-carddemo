# Scope: shared - Shared contracts

**Status: PROPOSED.** `tools/scope.py check` (the scope definition gate) passes when every boundary item below has an allowed decision. The architecture lead then approves the scope definition; agents never approve.

The closure (programs, entry points, copybooks, data stores) is generated in `BOUNDARY.md` next to this file. Don't copy it here; change the seeds in `../shared.json` to change it.

**Track:** foundation scope (phases 4 and 6 only: it maps and generates the shared copybooks and data stores the business scopes use). `tools/scope.py` keeps this line current. A business scope is a full scope (phases 3 to 8; the change board approves its runbook and going live stays a human decision) or a proof of concept (`"poc": true` in `../shared.json`, set with `define --poc`; phases 3 to 7, no cutover runbook). `tools/scope.py promote shared` turns a POC into a full scope and re-opens phase 8; the approvals of phases 3 to 7 stay. The foundation scope `shared` runs phases 4 and 6 only.

## Why this scope
- Business value and risk: settles the record layouts the POC depends on (COMMAREA COCOM01Y, account CVACT01Y, transaction-type DCLGEN DCLTRTYP, message/title/date helpers) before any POC code is generated, so business scopes do not each invent their own. Risk: a layout error here propagates to every scope; zoned/packed encodings and code page are open questions (readiness.md).
- Testable end to end because: each contract becomes a FixedRecord layout with round-trip property tests (bytes -> record -> bytes) on the seed data in `app/data/ASCII`, e.g. `app/data/ASCII/acctdata.txt:1` for CVACT01Y.
- Parity cases (batch jobs and online request/response pairs): no programs of its own; covered through the poc scope's COBTUPDT cases and layout round-trips.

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

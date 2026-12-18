# Scope: poc - POC: VSAM/MQ account and date inquiry + Db2 transaction types

**Status: PROPOSED.** `tools/scope.py check` (the scope definition gate) passes when every boundary item below has an allowed decision. The architecture lead then approves the scope definition; agents never approve.

The closure (programs, entry points, copybooks, data stores) is generated in `BOUNDARY.md` next to this file. Don't copy it here; change the seeds in `../poc.json` to change it.

**Track:** proof of concept (phases 3 to 7, stops after parity; no cutover runbook). `tools/scope.py` keeps this line current. A business scope is a full scope (phases 3 to 8; the change board approves its runbook and going live stays a human decision) or a proof of concept (`"poc": true` in `../poc.json`, set with `define --poc`; phases 3 to 7, no cutover runbook). `tools/scope.py promote poc` turns a POC into a full scope and re-opens phase 8; the approvals of phases 3 to 7 stay. The foundation scope `shared` runs phases 4 and 6 only.

## Why this scope
- Business value and risk: the two smallest self-contained apps (5 programs) exercise Db2 batch, CICS+Db2 screens, CICS+MQ request/reply and a VSAM read, so the kit is tested on each technology at low business risk.
- Testable end to end because: COBTUPDT (job MNTTRDB2) has a fixed 53-byte input and DISPLAY/return-code outputs and runs off-host under Open-COBOL-ESQL against PostgreSQL loaded from the legacy DDL. The CICS and MQ programs are not runnable here; their cases are recorded as not measured.
- Parity cases (batch jobs and online request/response pairs): `poc-mnttrdb2-*` (measured from the legacy program), `poc-ctli-*`, `poc-cttu-*`, `poc-cdra-*`, `poc-cdrd-*`, `poc-tranextr-*` (not measured, with reasons).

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
| `data:DSN:AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS` | data | legacy-system-of-record | legacy-system-of-record: the core app owns ACCTDATA; COACCT01 only reads it through a port | app/app-vsam-mq/cbl/COACCT01.cbl:396 |
| `lineage-out:DSN:AWS.M2.CARDDEMO.TRANCATG.PS->DSN:AWS.M2.CARDDEMO.TRANCATG.VSAM.KSDS` | lineage-out | feed-legacy | feed-legacy: the migrated table keeps its Db2 shape so the TRANCATG.PS unload can still feed the legacy VSAM load | app/jcl/TRANCATG.jcl:54 |
| `lineage-out:DSN:AWS.M2.CARDDEMO.TRANTYPE.PS->DSN:AWS.M2.CARDDEMO.TRANTYPE.VSAM.KSDS` | lineage-out | feed-legacy | feed-legacy: same for TRANTYPE.PS | app/jcl/TRANTYPE.jcl:54 |
| `navigation:COTRTLIC->COADM01C` | navigation | facade | facade: admin menu is outside the scope; the REST reply names XCTL COADM01C | app/app-transaction-type-db2/cbl/COTRTLIC.cbl:620 |
| `navigation:COTRTUPC->COADM01C` | navigation | facade | facade: same as COTRTLIC | app/app-transaction-type-db2/cbl/COTRTUPC.cbl:457 |

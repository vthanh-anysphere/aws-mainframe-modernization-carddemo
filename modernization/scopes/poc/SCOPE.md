# Scope: poc - POC: VSAM/MQ and transaction-type Db2 modules

**Status: PROPOSED.** `tools/scope.py check` (the scope definition gate) passes when every boundary item below has an allowed decision. The architecture lead then approves the scope definition; agents never approve.

The closure (programs, entry points, copybooks, data stores) is generated in `BOUNDARY.md` next to this file. Don't copy it here; change the seeds in `../poc.json` to change it.

**Track:** proof of concept (phases 3 to 7, stops after parity; no cutover runbook). `tools/scope.py` keeps this line current. A business scope is a full scope (phases 3 to 8; the change board approves its runbook and going live stays a human decision) or a proof of concept (`"poc": true` in `../poc.json`, set with `define --poc`; phases 3 to 7, no cutover runbook). `tools/scope.py promote poc` turns a POC into a full scope and re-opens phase 8; the approvals of phases 3 to 7 stay. The foundation scope `shared` runs phases 4 and 6 only.

## Why this scope
- Business value and risk: the sponsor picked the same two optional modules as the previous run (round 3) so the kit can be compared run to run. Together they cover CICS + Db2 (transaction-type list and update), a Db2 batch maintenance job (MNTTRDB2 -> COBTUPDT) and CICS + IBM MQ request/reply (COACCT01, CODATE01). The MQ programs use a partial-support product and the CMQ* copybooks are missing from the export, which is the main risk.
- Testable end to end because: COBTUPDT is a batch program with a file input (INPFILE, 53-byte records) and a Db2 table output. It can be run unmodified here with Open-COBOL-ESQL against PostgreSQL loaded from the legacy DDL and load control file (`app/app-transaction-type-db2/ddl/TRNTYPE.ddl`, `ctl/DB2LTTYP.ctl`). The four online programs need CICS (and MQ), which cannot run here, so they are not measured; their rules are proved by unit tests only.
- Parity cases (batch jobs and online request/response pairs): COBTUPDT: add, update, delete, invalid action code, update of a missing row, delete of a missing row, duplicate add, mixed batch (defined in phase 5 under `golden/`). Not measured: CTLI (COTRTLIC), CTTU (COTRTUPC), CDRA (COACCT01), CDRD (CODATE01).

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
| `data:DSN:AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS` | data | legacy-system-of-record | legacy-system-of-record: COACCT01 only reads it; batch and online writers stay on legacy |  app/app-vsam-mq/cbl/COACCT01.cbl:396 |
| `lineage-out:DSN:AWS.M2.CARDDEMO.TRANCATG.PS->DSN:AWS.M2.CARDDEMO.TRANCATG.VSAM.KSDS` | lineage-out | feed-legacy | legacy-job-unchanged: a POC never runs in production, so the weekly TRANEXTR extract keeps running on Db2; the extract format is not migrated or proved |  app/jcl/TRANCATG.jcl:54 |
| `lineage-out:DSN:AWS.M2.CARDDEMO.TRANTYPE.PS->DSN:AWS.M2.CARDDEMO.TRANTYPE.VSAM.KSDS` | lineage-out | feed-legacy | legacy-job-unchanged: same as TRANCATG |  app/jcl/TRANTYPE.jcl:54 |
| `navigation:COTRTLIC->COADM01C` | navigation | facade | facade: PF3 returns to the legacy admin menu through the facade |  app/app-transaction-type-db2/cbl/COTRTLIC.cbl:620 |
| `navigation:COTRTUPC->COADM01C` | navigation | facade | facade: PF3 returns to the legacy admin menu through the facade |  app/app-transaction-type-db2/cbl/COTRTUPC.cbl:457 |

# Scope: poc - POC: app-vsam-mq + app-transaction-type-db2 (two smallest apps by scope closure)

**Status: PROPOSED.** `tools/scope.py check` (the scope definition gate) passes when every boundary item below has an allowed decision. The architecture lead then approves the scope definition; agents never approve.

The closure (programs, entry points, copybooks, data stores) is generated in `BOUNDARY.md` next to this file. Don't copy it here; change the seeds in `../poc.json` to change it.

**Track:** proof of concept (stops after phase 7, no cutover runbook). A proof of concept (`"poc": true` in `../poc.json`, set with `define --poc`) stops after phase 7 (parity) and has no phase 8 cutover runbook. A full scope runs through phase 8: the change board approves its runbook and going live stays a human decision. `tools/scope.py promote poc` turns a POC into a full scope and re-opens phase 8; the approvals of phases 3 to 7 stay.

## Why this scope
- Business value and risk: the repo owner asked for a two-app POC using the two smallest and simplest apps. `tools/scope.py close` on each CardDemo app gave app-vsam-mq 2 programs / 909 LOC / 1 boundary item, app-transaction-type-db2 3 programs / 3,015 LOC / 3 boundary items, app-authorization-ims-db2-mq 8 programs / 3,147 LOC with IMS DB, and the core app 33 programs / 15,908 LOC. Together the two chosen apps exercise the kit on CICS screens over Db2 (COTRTLIC list/delete, COTRTUPC add/update), a Db2 batch maintenance program (COBTUPDT), and two MQ request/reply services over VSAM and the system clock (COACCT01, CODATE01). Risk is low because neither app owns a store that the rest of CardDemo writes: they only read ACCTDATA, and they feed TRANTYPE and TRANCATG to the core through legacy REPRO jobs.
- Testable end to end because: the generated Java and its PostgreSQL schema can be built and unit-tested. **Parity against real legacy runs is mostly not measurable on this VM.** Every program here depends on CICS, IBM MQ or Db2, and the repo owner's rule is that these are reported as not measured and never faked. No GnuCOBOL golden can be produced for COBTUPDT, whose every effect is an `EXEC SQL` statement on Db2, or for the CICS/MQ programs. This is the cost of choosing by size; a core batch job such as READACCT (CBACT01C) would have been byte-for-byte measurable.
- Parity cases (batch jobs and online request/response pairs). Each is named with its measurability; none can run here, so all are reported as **not measured**:
  - `poc-cobtupdt-maint`: MNTTRDB2 runs COBTUPDT with an INPFILE of A/U/D records against TRANSACTION_TYPE. Needs Db2. Not measured.
  - `poc-tranextr-unload`: TRANEXTR runs DSNTIAUL to unload TRANSACTION_TYPE and TRANSACTION_TYPE_CATEGORY to fixed-width PS files. Needs Db2. Not measured.
  - `poc-ctli-list`, `poc-ctli-delete`, `poc-cttu-add`, `poc-cttu-update`: CICS BMS screens over Db2. Not measured.
  - `poc-cdra-account-inquiry`: MQ request to COACCT01, a VSAM ACCTDATA read and an MQ reply. Needs CICS and MQ. Not measured.
  - `poc-cdrd-date-inquiry`: MQ request to CODATE01, a reply with the CICS ASKTIME/FORMATTIME date. Needs CICS and MQ, and is time-dependent. Not measured.
- Assumptions: the POC does not go live, so the boundary decisions below describe the target design that phases 4 to 6 build against. PostgreSQL 16 stands in for Db2 only for the migrated side.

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
| `data:DSN:AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS` | data | legacy-system-of-record | legacy-system-of-record — COACCT01 only reads accounts, while CBACT04C, CBTRN02C, COACTUPC and COBIL00C write them outside the scope. Migrating the store would force a sync-back for a read-only use, so the migrated COACCT01 reads ACCTDATA through a read-only account adapter (shared `account` table contract owned by `shared`) | app/app-vsam-mq/cbl/COACCT01.cbl:396 |
| `lineage-out:DSN:AWS.M2.CARDDEMO.TRANCATG.PS->DSN:AWS.M2.CARDDEMO.TRANCATG.VSAM.KSDS` | lineage-out | feed-legacy | feed-legacy — TRANSACTION_TYPE_CATEGORY moves with this scope, so the migrated TRANEXTR must keep writing TRANCATG.PS in the DSNTIAUL fixed-width layout. The legacy TRANCATG REPRO job then loads the VSAM file CBTRN03C reads. Format parity is a named case (`poc-tranextr-unload`), not measured here because the golden needs Db2 | app/jcl/TRANCATG.jcl:54 |
| `lineage-out:DSN:AWS.M2.CARDDEMO.TRANTYPE.PS->DSN:AWS.M2.CARDDEMO.TRANTYPE.VSAM.KSDS` | lineage-out | feed-legacy | feed-legacy — same reasoning for TRANSACTION_TYPE to TRANTYPE.PS (60-byte type plus description layout) and on to the TRANTYPE VSAM file read by CBTRN03C. Choosing legacy-job-unchanged would leave the legacy Db2 table as the source and make the migrated COTRTUPC edits invisible to the core batch | app/jcl/TRANTYPE.jcl:54 |
| `navigation:COTRTLIC->COADM01C` | navigation | facade | facade — PF3 from the list screen returns to the legacy admin menu (COTRTLIC.cbl:603, XCTL at :620); same facade route as COTRTUPC. Added by hand because SCOPE.md is not regenerated when the closure gains a boundary item | app/app-transaction-type-db2/cbl/COTRTLIC.cbl:620 |
| `navigation:COTRTUPC->COADM01C` | navigation | facade | facade — PF3 and exit from the update screen return to the legacy admin menu (COADM01C), which stays on CICS. The facade routes the transfer with the COMMAREA fields COCOM01Y carries | app/app-transaction-type-db2/cbl/COTRTUPC.cbl:457 |

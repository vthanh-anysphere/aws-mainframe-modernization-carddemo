---
name: cutover-planning
description: Plan the cutover from a mainframe system to the migrated Java/PostgreSQL system - strangler or parallel run, data migration, reconciliation, rollback and zero-trust deployment checks. Use for phase 8 or when asked how to go live, run in parallel, or roll back.
disable-model-invocation: true
---

# Cutover planning

Write `modernization/cutover/CUTOVER_RUNBOOK.md` from `templates/cutover-runbook.md`.

## Strategy per wave

- **Batch jobs:** run the parallel job for N cycles, with the legacy system remaining the system of record. Reconcile every output (record counts, control totals, hash totals) with `tools/parity.py` in case-per-cycle mode. Switch once N consecutive cycles reconcile and the business signs off.
- **Online transactions:** use a strangler pattern by transaction id. Route a percentage or a user cohort through a facade, and shadow-compare responses before switching writes. Keep these steps human-led, with a named owner at each one.
- **Shared data:** decide which side owns writes during coexistence. Use change data capture or a sync job for the other direction, and never dual-write without reconciliation.

## Data migration

Freeze, unload (with record counts and checksums), convert (EBCDIC and packed decimal per `DATA_MAPPING.md`), load, then reconcile counts, sums and hashes per table. Rehearse at least twice on production-sized copies and time each step.

## Rollback

Define the triggers ahead of time (for example a reconciliation break, an error rate, or a latency SLO), the decision owner, the time window, and the exact steps. Rollback must be rehearsed.

## Zero-trust deployment checklist

- Workload identity for services, with no long-lived keys or credentials checked into code or images.
- Private networking only, with no public endpoints. Service-to-service traffic uses mTLS. Egress goes through an allow list.
- Secrets come from a managed secret store, with rotation tested.
- Database access uses IAM-based auth where available, least-privilege roles, and encryption at rest and in transit.
- Audit logging on data access and admin actions, retained to the regulatory requirement.
- Infrastructure as code with policy checks in CI, and signed images and provenance.

## With scopes
A full scope writes `modernization/cutover/<scope>/CUTOVER_RUNBOOK.md`. The facade routes exactly the scope's transactions and the scheduler its jobs (`closure.json` → `entry_points`). The data co-existence plan comes from the boundary decisions in the scope's `SCOPE.md`: the old system stays the system of record behind a bridge, changes sync back, the scope feeds jobs that stay behind, or jobs are split. The change board approves each scope's runbook, and going live stays a human decision. A proof-of-concept scope has no phase 8 until someone runs `modernize.mjs scope promote <scope>`.

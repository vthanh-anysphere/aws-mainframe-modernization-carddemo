# Cutover runbook: <system / wave>

**Status: DRAFT.** Change board approval required.

## Strategy
| Wave | Strategy (parallel run / strangler) | Why | Owner |
|---|---|---|---|

## Parallel run and reconciliation
- Cycles required before switch:
- Reconciliation per output (counts, control totals, hash totals) - tool: `tools/parity.py` (one case per cycle)
- Break handling and escalation:

## Data cutover
| Step | Command / procedure | Owner | Expected duration | Verification |
|---|---|---|---|---|
| Freeze | | | | |
| Unload | | | | |
| Convert | | | | |
| Load | | | | |
| Reconcile | | | | |

## Go / no-go criteria
- Functional parity >= <threshold>% with documented exceptions
- All approved rules implemented and tested (`tools/trace_check.py` green)
- Rehearsal completed N times within the window

## Rollback
- Triggers:
- Decision owner:
- Steps:
- Data reconciliation after rollback:

## Zero-trust deployment checklist
- [ ] Workload identity; no long-lived keys
- [ ] Private networking; no public endpoints; mTLS between services; egress allow list
- [ ] Secrets in a managed secret store; rotation tested
- [ ] Database IAM auth / least-privilege roles; encryption at rest and in transit
- [ ] Audit logging on data access and admin actions
- [ ] Signed images, provenance, policy checks in CI

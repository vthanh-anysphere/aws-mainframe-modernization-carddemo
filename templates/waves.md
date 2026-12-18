# Migration waves: <system name>

**Status: PROPOSED.** After `modernize.mjs gate 2-graph` passes, the architecture lead approves with `node <kit>/runner/modernize.mjs approve 2-graph --by "Name, role"`.

## Dynamic call/XCTL resolutions
| Caller | Variable | Resolved targets | Evidence (file:line) |
|---|---|---|---|

## Shared contracts (settle in phase 4 first)
| Copybook | Used by N programs | Becomes (record / table) |
|---|---|---|

## First slice
- Scope:
- Why this slice (testable end to end, business value, risk):
- Parity cases:

## Scheduler order
_From `waves.json` -> `scheduler`: which scheduler drives job order (see the Technology profile section of FINDINGS.md), the job edges used, each next-cycle link (`next_cycle_edges`: a link back to a loop's start-of-day job, ignored for order), each loop with no clear start (`unbroken_cycles`), each gap (unread scheduler input, jobs with no JCL) and each order conflict, with what you decided. List every next-cycle link on its own row so approvers can confirm the start-of-day job._
| Item | Jobs / programs | Decision | Evidence (file:line) |
|---|---|---|---|
| Next-cycle link (start-of-day job: ...) | FROMJOB -> STARTJOB | ignored for order; confirm the loop starts at STARTJOB | |

## Technology handling
_Every program that uses a product below deep kit support (`waves.json` -> `technologies`; the gate lists any you miss): which wave it is in and how the hand work is done._
| Program | Product (kit support) | Wave | Treatment |
|---|---|---|---|

## Waves
| Wave | Programs | LOC | Runtime | Depends on (calls / schedule) | Parity cases |
|---|---|---|---|---|---|

---
name: dependency-graph
description: Build the program/data dependency graph of a mainframe system and plan migration waves and slices. Use for phase 2, when ordering a migration, finding shared copybook contracts, resolving dynamic CALL/XCTL targets, or picking the first vertical slice.
disable-model-invocation: true
---

# Dependency graph and waves

```bash
python3 tools/depgraph.py --inventory modernization/inventory/inventory.json --out modernization/graph
```

Outputs:
- `graph.json`: nodes (programs, copybooks, data stores, jobs) and edges (`calls`, `copies`, `uses`, `executes`, and `precedes` for scheduler order between jobs), each with file:line.
- `graph.mmd`: a Mermaid picture (copybook edges are omitted for readability).
- `waves.json`: strongly connected components of the call graph, ordered leaves-first and by scheduler order. Wave 0 calls nothing else in scope and has no scheduler predecessors; every later wave only calls earlier waves and runs after them in the schedule (Control-M conditions, CA-7 and other predecessors and triggers; order passes through jobs that run no in-scope program). Each unit lists `scheduled_after` and `technologies` (products and kit support from the phase 1 technology profile). `scheduler.gaps` lists unread scheduler input and jobs with no JCL. A loop of jobs (a daily schedule whose last job triggers its first) is cut at its start-of-day job: the job whose links back from inside the loop, once ignored, leave no cycle, with the fewest distinct jobs linking back when several qualify. Those links are listed in `scheduler.next_cycle_edges` with `file:line` and the rest of the loop's order is kept. A loop with no clear start (a tie, as in a plain ring) is listed in `scheduler.unbroken_cycles` and all its edges become order conflicts. `scheduler.order_conflicts` lists scheduler edges not used because they contradict the call graph or sit in such a loop. Status: PROPOSED.

## Your job

0. **Scheduler and technology.** Read the Technology profile section of `modernization/inventory/FINDINGS.md`. Confirm which scheduler drives job order, and record each scheduler gap and order conflict with a decision. Name every program with a below-deep product in the "Technology handling" table, with its wave and how the hand work is done.
1. **Resolve dynamic targets.** For `CALL WS-PGM` or `XCTL PROGRAM(CDEMO-TO-PROGRAM)`, find the MOVEs of literals into that data item and record each resolution with citations. Add the edges to `WAVES.md` (do not hand-edit graph.json; re-run the tool after adding notes if you extend it), and write the same resolutions to `modernization/graph/dynamic_targets.json` (shape in `templates/dynamic-targets.json`; `kind: navigation` for XCTL to a screen or menu option, `call` for CALL or LINK). Scopes are closed over them.
2. **Shared contracts first.** Copybooks used by many programs (listed in `waves.json` -> `shared_contracts`) become shared Java records and PostgreSQL tables. They must be settled in phase 4 before any wave that uses them.
3. **Pick the first slice.** Prefer one batch job end to end (JCL -> programs -> files/tables) with known inputs and outputs, because it can be proved byte-for-byte. Online transactions come after the data layer exists.
4. **Size each wave** in LOC and complexity, and name its parity cases.
5. Write `modernization/graph/WAVES.md` from `templates/waves.md`. The gate runs `tools/graph_gate.py`, which fails unless WAVES.md names every program that uses a product below deep kit support. Record the gate: `node <kit>/runner/modernize.mjs gate 2-graph`. It ends at `awaiting-approval`. The architecture lead approves in their own terminal (`node <kit>/runner/modernize.mjs approve 2-graph --by "Name, role"`); agents never run `approve`.

## Scopes: carrying one chunk at a time

Phases 0 to 2 always cover the whole export. A **scope** is the chunk a team then carries through phases 3 to 8: one or two modules for a proof of concept, a functional area, a set of transactions and jobs. It lives in `modernization/scopes/<id>.json` and `tools/scope.py` works out what it really contains.

```bash
python3 tools/scope.py define poc --dir modernization/scopes --modules legacy/mod-a,legacy/mod-b --poc --title "POC: ..."
python3 tools/scope.py check --scope modernization/scopes/poc.json --inventory modernization/inventory/inventory.json \
    --waves modernization/graph/waves.json --dynamic modernization/graph/dynamic_targets.json
```

- **Seeds:** `--transactions` (CICS or IMS ids), `--jobs`, `--modules` (a source folder prefix as it appears in inventory `file` paths, which brings its programs, CSD transactions and JCL; or a CICS CSD group name such as the core application's group, which brings the group's transactions and programs. A folder holding only copybooks, maps or data is a warning, not an error), `--programs`, `--waves`. `--exclude` keeps a called program out (it becomes a `call` boundary), `--depends-on` names scopes whose programs this one uses but doesn't own, `--follow-navigation` pulls XCTL targets in.
- **Closure:** CALL, CICS LINK and START targets are pulled in transitively; XCTL is navigation and stays a boundary (the facade routes it). Data stores are matched by DSN across batch DDs and CICS FILEs, plus Db2 tables and IMS; readers and writers come from CICS verbs, SQL operations, DL/I functions and COBOL OPEN modes. Utility steps (copy, REPRO, SORT, Db2 unload) carry data between stores, so a store fed into or out of the scope by a job is found too.
- **Outputs** in `modernization/scopes/<id>/`: `closure.json` (with `closure_hash`), `BOUNDARY.md` (generated) and `SCOPE.md` (drafted from `templates/scope.md`). Later runs never overwrite it: they add a row, without a decision, for each new boundary item, warn about rows whose item left the closure, and refresh the generated Track line.
- **Gate:** `check` fails until every boundary item has an allowed decision in `SCOPE.md`: `navigation` facade/disable, `call` bridge, `data` legacy-system-of-record (default) / migrate-with-sync-back, `lineage-out` feed-legacy / legacy-job-unchanged, `lineage-in` legacy-job-unchanged / sync-into-scope, `job` split-job / keep-job-on-legacy. A decision is the allowed word, optionally followed by a note: `facade: note`, `facade - note` and `facade (note)` all work. Pulling more into the scope is a change of seeds, not a decision. It also fails on unknown seeds, unresolved dynamic targets in owned programs, and a program owned by two scopes. A dynamic CALL, LINK or XCTL whose data item has candidate literals in the inventory (VALUE or MOVE) gets an edge to every candidate, so an XCTL to a candidate outside the scope is a `navigation` boundary. A resolution of the same program and data item in `graph/dynamic_targets.json` replaces the candidates.
- **Proof of concept:** `--poc` marks the scope as a POC: it stops after phase 7 (parity) and has no phase 8 cutover runbook. A full scope runs through phase 8, the change board approves its runbook, and going live stays a human decision. `tools/scope.py promote <id>` turns a POC into a full scope and re-opens phase 8; the flag is not part of `closure_hash`, so the approvals of phases 3 to 7 stay.
- **Ownership:** each program has exactly one owning scope. Copybooks and data stores used outside a scope are shared contracts owned by the foundation scope `shared` (`define` creates `shared.json` with the first business scope; `check --scope .../shared.json` lists what it owns).
- Write the reasons and parity cases in `SCOPE.md`, then the architecture lead approves the scope definition. Agents never approve.

## Rules of thumb

- Cycles migrate together or get an anti-corruption interface. Never half-migrate a cycle.
- Don't split a program across waves.
- A program called from both batch and online gets its batch behaviour proved first.

---
name: dependency-graph
description: Build the program/data dependency graph of a mainframe system and plan migration waves and slices. Use for phase 2, when ordering a migration, finding shared copybook contracts, resolving dynamic CALL/XCTL targets, or picking the first vertical slice.
---

# Dependency graph and waves

```bash
python3 tools/depgraph.py --inventory modernization/inventory/inventory.json --out modernization/graph
```

Outputs:
- `graph.json`: nodes (programs, copybooks, data stores, jobs) and edges (`calls`, `copies`, `uses`, `executes`), each with file:line.
- `graph.mmd`: a Mermaid picture (copybook edges are omitted for readability).
- `waves.json`: strongly connected components ordered leaves-first. Wave 0 calls nothing else in scope, and every later wave only calls earlier waves. Status: PROPOSED.

## Your job

1. **Resolve dynamic targets.** For `CALL WS-PGM` or `XCTL PROGRAM(CDEMO-TO-PROGRAM)`, find the MOVEs of literals into that data item and record each resolution with citations. Add the edges to `WAVES.md` (do not hand-edit graph.json; re-run the tool after adding notes if you extend it).
2. **Shared contracts first.** Copybooks used by many programs (listed in `waves.json` -> `shared_contracts`) become shared Java records and PostgreSQL tables. They must be settled in phase 4 before any wave that uses them.
3. **Pick the first slice.** Prefer one batch job end to end (JCL -> programs -> files/tables) with known inputs and outputs, because it can be proved byte-for-byte. Online transactions come after the data layer exists.
4. **Size each wave** in LOC and complexity, and name its parity cases.
5. Write `modernization/graph/WAVES.md` from `templates/waves.md`. A human approves it (`node runner/modernize.mjs approve 2-graph --by "Name, role"`).

## Rules of thumb

- Cycles migrate together or get an anti-corruption interface. Never half-migrate a cycle.
- Don't split a program across waves.
- A program called from both batch and online gets its batch behaviour proved first.

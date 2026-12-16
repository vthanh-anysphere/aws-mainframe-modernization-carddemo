---
name: mainframe-modernization
description: Opinionated end-to-end playbook for modernizing COBOL, PL/I and Assembler mainframe systems (Db2, IMS, VSAM data) to maintainable Java on PostgreSQL. Use when starting or resuming a mainframe migration, when asked "where are we" in the pipeline, or when choosing the next phase. Works interactively in the IDE (no runner needed) or through runner/modernize.mjs.
---

# Mainframe modernization playbook

This is the entry point. Every phase has its own skill; this one tells you which phase you are in and what "done" means.

## The pipeline

| # | Phase | Skill | Output under `modernization/` | Gate | Human gate |
|---|---|---|---|---|---|
| 0 | Readiness | mainframe-inventory | `readiness.md` | file exists | - |
| 1 | Inventory | mainframe-inventory | `inventory/inventory.json`, `INVENTORY.md`, `FINDINGS.md` | `inventory_gate.py`: schema, citations, every gap explained | - |
| 2 | Dependency graph + waves | dependency-graph | `graph/graph.json`, `waves.json`, `WAVES.md` | files exist | Architecture lead approves waves |
| 3 | Business rules | business-rule-extraction | `rules/programs/*.json`, `TRACEABILITY.md` | `tools/trace_check.py` passes | SME approves each rule |
| 4 | Data mapping | data-mapping | `data/*`, `DATA_MAPPING.md`, Flyway `V*.sql` | files exist | Data owner approves schema |
| 5 | Golden harness | parity-testing | `golden/<case>/`, `parity/HARNESS.md` | golden outputs exist | - |
| 6 | Java generation | java-generation | `migrated/` (one wave at a time) | build passes | - |
| 7 | Verify | parity-testing + equivalence-diff-triage | `parity/report.md`, `TRACEABILITY.md` | parity >= threshold AND every approved rule implemented + tested | - |
| 8 | Cutover | cutover-planning | `cutover/CUTOVER_RUNBOOK.md` | file exists | Change board approves |

## How to work

1. Read `modernize.config.json` for paths, the target stack and the parity threshold. If it is missing, copy `modernize.config.example.json` and ask the user to confirm the values.
2. Check `modernization/.runner-state.json` (if present) to see which phases passed and which approvals are recorded.
3. Run the deterministic tool for the phase first (`tools/*.py`). It produces facts with file:line evidence. You interpret those facts; you do not re-derive them by reading every file by hand.
4. Stay inside the phase. Do not generate Java during rule extraction, and do not edit rules during generation.
5. Finish by running the phase gate yourself. Report the result in one paragraph: what passed, what failed, what needs a human.

## Non-negotiables (also enforced by rules and hooks)

- The legacy tree and golden outputs are read-only. They are the specification and the answer key.
- Money and all decimal fields use `BigDecimal` in Java and exact `NUMERIC(p,s)` in PostgreSQL. Never floating point.
- Behaviour parity first, refactoring second. Quirks are preserved and documented, never silently "fixed".
- Every business rule has an id, a source citation, and a human approver before it is implemented.
- A phase is not done until its gate passes. "Looks right" is not a gate.

---
name: mainframe-modernization
description: Opinionated end-to-end playbook for modernizing COBOL, PL/I and Assembler mainframe systems (Db2, IMS, VSAM data) to maintainable Java on PostgreSQL. Use when starting or resuming a mainframe migration, when asked "where are we" in the pipeline, or when choosing the next phase. In the IDE, each phase still goes through runner/modernize.mjs (`run <phase> --runtime ide`, then `gate <phase>`) so gate results are recorded the same way as headless runs.
---

# Mainframe modernization playbook

This is the entry point. Every phase has its own skill; this one tells you which phase you are in and what "done" means.

## The pipeline

| # | Phase | Skill | Output under `modernization/` | Gate | Human gate |
|---|---|---|---|---|---|
| 0 | Readiness | mainframe-inventory | `readiness.md` (incl. target-memory decisions and the pilot slice) | file exists | - |
| 1 | Inventory | mainframe-inventory | `knowledge-sources.json` (`paths.knowledgeSources`, default project root), `knowledge/claims.json`, `inventory/inventory.json`, `INVENTORY.md`, `FINDINGS.md` | `inventory_gate.py`: schema, citations, every gap explained; `knowledge.py check`: the user was asked about external sources, every claim cites its source and the code | - |
| 2 | Dependency graph + waves | dependency-graph | `graph/graph.json`, `waves.json`, `WAVES.md` | files exist; `graph_gate.py`: every program using a product below deep kit support named | Architecture lead approves waves |
| 3 | Business rules | business-rule-extraction | `rules/programs/*.json`, `TRACEABILITY.md` | `tools/trace_check.py` passes | SME approves each rule |
| 4 | Data mapping | data-mapping | `data/*`, `DATA_MAPPING.md`, Flyway `V*.sql`; seeds `migrated/` with the primitives, reference slices and build checks (`seed_target.py`) | `data_gate.py` | Data owner approves schema |
| 5 | Golden harness | parity-testing | `golden/<case>/` (outputs, `inputs/case.json`), `parity/HARNESS.md` | `parity_cases.py check` (case contract) and `parity_coverage.py check`: at least one measured case, every program named by a case | - |
| 6 | Java generation | java-generation | `evidence/<wave>.md` first, then `migrated/` (one wave at a time) | `seed_target.py check`, `guardrail_scan.py`, evidence declared, `commands.test` (warnings as errors, Checkstyle, ArchUnit, tests, SpotBugs) | - |
| 7 | Verify | parity-testing + equivalence-diff-triage | `parity/report.md`, `parity/diffs/`, `TRACEABILITY.md` | `parity_run.py` over all cases (not-measured count) >= threshold with approved normalisations, AND every approved rule implemented + tested, AND every declared evidence artifact exists | - |
| 8 | Cutover | cutover-planning | `cutover/CUTOVER_RUNBOOK.md` | file exists | Change board approves |

## How to work

In the IDE you are the agent the runner would otherwise start, so you drive the same runner and it records the same state. `<kit>/runner/modernize.mjs` is `runner/modernize.mjs` when the kit is the workspace; in an installed project the session context names the path (the kit is at `$MODERNIZATION_KIT`, or else at `kit_location` in `.cursor/modernization-kit-manifest.json`, relative to the repository). Add `--config <path>` when you run it from a folder other than the one holding `modernize.config.json`.

1. Read `modernize.config.json` for paths, the target stack and the parity threshold. If it is missing, copy `modernize.config.example.json` and ask the user to confirm the values.
2. Run `node <kit>/runner/modernize.mjs status` to see which phases passed and which approvals are recorded (the state lives in `modernization/.runner-state.json`).
3. Start the phase: `node <kit>/runner/modernize.mjs run <phase> --runtime ide`. It refuses if an earlier human gate is not approved, runs the phase's deterministic tools (`tools/*.py` and, for phases 5 and 7, the configured project commands), prints the phase prompt and marks the phase `in-progress`. The tools produce facts with file:line evidence. You interpret those facts; you do not re-derive them by reading every file by hand. For phases that fan out (3 per program, 6 per wave), add `--only <PROGRAM|wave-N>` for each unit.
4. Do what the printed prompt says, using the phase skill. Stay inside the phase. Do not generate Java during rule extraction, and do not edit rules during generation. Running a gate tool directly (for example `tools/inventory_gate.py`) is fine while you iterate.
5. Record the gate: `node <kit>/runner/modernize.mjs gate <phase>`. It runs every check in `runner/phases.json` (files, globs and commands) and records `passed`, `awaiting-approval` or `failed` with the failures. On a failure, fix the first one and run `gate` again. The phase is done only when the recorded gate passes. Re-running the gate (or the phase headless) on a phase that is already approved withdraws that approval: the phase goes back to `awaiting-approval` or `failed`, the old approval moves to the phase's `history`, and later phases are blocked until a human approves again. Tell the user when you do this. A gate pass and an approval also record a hash of the phase's outputs. When those files change afterwards (a re-run pre-step, a hand edit), `status` and the progress page flag the phase as stale. The next `run` or `gate` that depends on it marks it `stale` and stops until it is re-gated and, for a human gate, approved again.
6. Report the result in one paragraph: what passed, what failed, and, for phases with a human gate, who must approve. A named human runs `node <kit>/runner/modernize.mjs approve <phase> --by "Name, role"` in their own terminal. You never run `approve` and never edit `.runner-state.json`. In the IDE a hook denies both, the runner refuses `approve` with a personal key in an agent session (`CURSOR_AGENT` or `MODERNIZE_AGENT` set), and every approval is a signature checked against `approvers.json`: an unsigned or edited approval does not count, and `status` shows it `UNVERIFIED`. The one exception is a run where the named approver has explicitly delegated that approval to you and created a delegate key for it (`approver init --delegated-by`, in their terminal). Then `approve <phase> --key <delegate key>` records it as delegated, and `status` and the progress page show it. `--force` is never available to an agent.

After every `run`, `gate` and `approve` the runner rebuilds `modernization/progress.html` (phases, gates, approvals, gaps, open questions, waves) and the repository wiki `modernization/wiki/` from the recorded state and the phase outputs. Point people at them instead of writing status summaries by hand; `node <kit>/runner/modernize.mjs report` rebuilds both, and the `migration-dashboard` skill (`/migration-dashboard`) rebuilds them and opens them in Cursor's built-in browser. Wiki citations link to the legacy code on GitHub, pinned to a commit; if the wiki build fails because no base URL was found, ask the user for `wiki.sourceBaseUrl`. Never edit the generated HTML; fix the source it reads.

## Waves: pilot first, then feedback and ablation

The first wave is the pilot slice chosen in phase 2. After it, and after every wave, fill `templates/ablation-log.md` as `modernization/ablation[/<scope>]/<wave>.md` (each unit writes `<unit>.md` there first): each problem is fixed where the next wave will learn it (a `platform.cobol` primitive, a reference slice, or a check), and each rule or skill sentence that changed nothing is deleted or turned into a check. Why: `docs/INVERTED_PYRAMID.md`.

## Working in a scope

If `modernization/scopes/` holds scope files, phases 3 to 8 run per scope (`docs/PHASES.md`, "Scopes"). `status` lists the system phases, then each scope with its definition and phases.
- Add `--scope <id>` to every `run`, `gate` and `approve` for phases 3 to 8. Phases 0 to 2 never take it.
- Work only inside the scope: its programs, copybooks, data stores and entry points are in `scopes/<id>/closure.json`, and its boundary decisions are in `SCOPE.md`. Follow a recorded decision (facade, bridge, legacy system of record, and so on) instead of changing code another scope owns.
- A scope's phases start once a human has approved its definition. You may run `scope define`, `scope show` and `scope gate`; the architecture lead runs `approve scope --scope <id>`.
- A proof-of-concept scope stops after 7-verify, and its phase 8 is not applicable. Only promote it (`scope promote <id>`) when the user asks.
- If the runner reports that a scope's closure changed and the scope is now `stale`, tell the user. The scope needs a new `scope gate` and approvals before its phases continue.
- If the runner says a phase's "outputs changed since approval", the approved files were edited afterwards. Tell the user which files; the phase needs a new gate and a fresh human approval. Never edit another scope's outputs, or the shared Flyway files from a business scope, to get past a gate.

`run <phase> --runtime dry-run` is only a preview: it records nothing and skips gate commands and project scripts. Don't use it to do a phase.

## Non-negotiables (also enforced by rules and hooks)

- The legacy tree and golden outputs are read-only. They are the specification and the answer key.
- Decimals, suppressions, layering and read-only sources are enforced by the build, hooks and gates. A failure is fixed at its cause, never suppressed or weakened.
- Behaviour parity first, refactoring second. Quirks are preserved and documented, never silently "fixed".
- Every business rule has an id, a source citation, and a human approver before it is implemented.
- A phase is not done until `modernize.mjs gate <phase>` records a pass. "Looks right" is not a gate.
- Only a named human records an approval.

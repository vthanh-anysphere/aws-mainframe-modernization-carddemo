---
name: java-generation
description: Generate Java and PostgreSQL access code from COBOL/PL/I/Assembler, wave by wave, on the seeded target project (shared COBOL primitives, reference slices, build checks), preserving behaviour exactly and tracing every business rule. Phase 6 of the modernization pipeline; the runner's phase prompt names this file.
disable-model-invocation: true
---

# Java generation

Adapted and generalised from an internal COBOL-to-Java demo skill (see NOTICE.md). That skill's core loop, layouts first and verify after every change, is kept as-is.

The target project in `migrated/` is the memory agents learn from. Phase 4 seeded it from `templates/target-project`: `platform.cobol` primitives, two reference slices (`reference.latefee` batch, `reference.settlement` online) and a build that fails on floating point, suppressions, layer breaks, WORKING-STORAGE classes, unordered output and compiler warnings. Copy what is there; do not restate it.

## The loop (per wave)

0. **Pilot first.** The first wave is the pilot slice named in `readiness.md`. Run the post-wave review (below) before starting wave 2.
1. **Declare evidence** in `modernization/evidence/<wave>.md` (`templates/evidence.md`) before coding: parity cases, rule ids, and for posting, settlement, restart or allocation logic a statechart and its property tests.
2. **Products below deep support.** Before coding, record in `migrated/MIGRATION_NOTES.md` the MQ target and queue names, the Java equivalent of each LE callable service (CEE*), and whether each Assembler program is rewritten, wrapped or replaced.
3. **Layouts before logic.** Read the copybooks and the approved phase 4 mapping, then the programs. Express each layout as a `RecordLayout`; never infer a width from sample data when a PIC states it.
4. **Copy a reference slice.** Batch: `reference.latefee` (file adapter, use case, domain rules, control totals, edited report). Online: `reference.settlement` (COMMAREA request/reply, state machine, ports). Split one program into domain rules, a use case and adapters; keep the legacy order of operations.
5. **Trace rules.** `@BusinessRule("BR-...")` on each implementing method; at least one test names the id. Test values come from the export with a citation; never invent vendor codes (MQ reason codes, SQLCODEs, CICS RESP values, abend or return codes) — record an open question instead.
6. **State-heavy logic gets properties.** Posting, settlement, restart and rounding allocation get jqwik properties (conservation, no double posting, allocation sums to the total) and, for flows, a stateful `ActionChain` test; see the settlement reference slice.
7. **Verify after every meaningful change:** `commands.build`, then `tools/parity_run.py`; read the first divergence in `diffs/`. The migrated runner (`parity.actualCommand`) follows the case contract in `.cursor/skills/parity-testing/SKILL.md`.
8. **Flag, don't fix.** Suspected defects go in `migrated/MIGRATION_NOTES.md` with the rule id; the equivalence run reproduces them.
9. **Parallel units share primitives, not edits.** While other units of the wave run, don't create `platform.cobol` classes; keep a missing helper in the slice and list it as a primitive candidate. `seed_target.py check` fails on duplicate class names and on the same static helper in two `platform.cobol` classes.
10. **SpotBugs EI_EXPOSE_REP2** fires when a constructor keeps an injected object whose methods look like mutators (`insert`, `update`, `delete`, `add`, `set...`), and on an injected `JdbcTemplate`. Name port methods as the reference slices do (`find...`, `save...`, `record...`). For `JdbcTemplate`, change the adapter's design rather than suppress the finding, and record the fix in the ablation log so it becomes part of a reference slice.
11. **jqwik properties** take jqwik's `@Label`, never JUnit's `@DisplayName`: jqwik skips such a property without failing (`TestConventionsTest` rejects the pair).
12. **Refactor only after green.** Replace GO TO flow with methods, the COMMAREA with explicit parameters, OCCURS limits with collections. Re-run parity after refactoring.

## After each wave: feedback and ablation

Each unit writes its log to `modernization/ablation[/<scope>]/<unit>.md` (from `templates/ablation-log.md`); after the wave, merge them into `<wave>.md` in the same folder and add the primitive candidates once. For every problem the wave hit, put the fix where the next wave will learn it: a primitive (with a test), a reference slice, or a check (ArchUnit rule, Checkstyle rule, gate) — not only in the pull request. Then ablate: remove each rule or skill sentence that did not change an output this wave, and turn each one a check could enforce into that check. A human reviews the log.

## COBOL semantics that bite

[references/cobol-semantics.md](references/cobol-semantics.md) maps COBOL storage, arithmetic, editing, files and control flow onto the primitives. [references/pli-and-assembler.md](references/pli-and-assembler.md) covers non-COBOL sources.

## With scopes

Phase 6 fans out over the system waves that contain the scope's programs, in wave order. Each scope is its own slice package; ArchUnit keeps slices independent. Records for shared copybooks come from the foundation scope `shared` (its phase 6, package `<base>.shared`). A call or navigation to a program outside the scope becomes an interface plus an adapter to the existing program, following the boundary decision in `SCOPE.md` (`bridge`, `facade`), recorded in `MIGRATION_NOTES.md`. Every scope shares the build gate, so keep it green.

---
name: java-generation
description: Generate maintainable Java (Spring Boot by default, configurable) and PostgreSQL access code from COBOL/PL/I/Assembler, wave by wave, preserving behaviour exactly and tracing every business rule. Use for phase 6, when porting a program, scaffolding the migrated project, or translating COBOL semantics (COMP-3, edited PICs, GO TO flow, COMMAREA) to Java.
---

# Java generation

Adapted and generalised from an internal COBOL-to-Java demo skill (see NOTICE.md). That skill's core loop, layouts first and verify after every change, is kept as-is.

## Defaults (from `modernize.config.json`, all configurable)

Java 21, Spring Boot 3 (the opinionated default, not a requirement; swap via `target.framework`), Maven, PostgreSQL via Spring JDBC or JPA, Flyway, JUnit 5. Base package `target.basePackage`.

## The loop (per wave)

0. **Products below deep support.** The runner lists them for each wave (from the Technology profile section of `modernization/inventory/FINDINGS.md`). Before coding, decide and record in `migrated/MIGRATION_NOTES.md` the MQ target and queue names, the Java equivalent of each LE callable service (CEE*), and whether each Assembler program is rewritten, wrapped or replaced.
1. **Layouts before logic.** Read the copybooks and the approved phase-4 mapping, then the programs. Never infer a width from sample data when a PIC states it.
2. **Scaffold once.** `migrated/pom.xml` builds exactly one runnable artifact. Batch jobs become a CLI entry point (`ApplicationRunner`) with the same parameters as the JCL (dates, control cards, file paths). Online transactions become REST or messaging endpoints behind an interface that mirrors the COMMAREA or channel contract.
3. **First pass is structural.** One service class per COBOL program, Java records per copybook, and a repository per table. Keep the same order of operations as the legacy program.
4. **Trace rules in code.** Every method that implements an approved rule carries the id (`// BR-INTCALC-004` or `@BusinessRule("BR-INTCALC-004")`). Every approved rule has at least one JUnit test whose name or `@DisplayName` contains the id.
5. **Build and verify after every meaningful change:** run `commands.build`, then the phase-7 parity command. Read the first divergence only. The migrated runner (`parity.actualCommand`) follows the case contract in the `parity-testing` skill: it reads `golden/<case>/inputs/case.json` and its inputs (fixed-length records have no newlines), and writes exactly the listed outputs. The phase 6 gate runs `commands.test`, which must run the tests; a gate command that skips them (`-DskipTests`, `-Dmaven.test.skip`, `-x test`) fails.
6. **Flag, don't fix.** Suspected defects go in `migrated/MIGRATION_NOTES.md` with the rule id. The equivalence run reproduces them.
7. **Refactor only after green.** Replace GO TO flow with methods, the COMMAREA with explicit parameters and return values, OCCURS limits with collections, and hardcoded tables with configuration. Re-run parity after refactoring.

## COBOL semantics that bite

Read [references/cobol-semantics.md](references/cobol-semantics.md) before writing formatting or arithmetic code. Read [references/pli-and-assembler.md](references/pli-and-assembler.md) for non-COBOL sources.

## Never

- Use `double` or `float` for money or decimal PICs, or a `long` of cents to dodge a rounding bug.
- Use `HashMap` iteration or `sorted()` where the legacy order is file or key order. Use `LinkedHashMap` or ordered lists.
- Write a status or output file to stdout. Logging and banners own stdout.
- Change behaviour to "improve" it during the equivalence run.

## With scopes
Phase 6 fans out over the system waves that contain the scope's programs, in wave order. Put each scope in its own package. Records for shared copybooks come from the foundation scope `shared` (its phase 6). A call or navigation to a program outside the scope becomes an interface plus an adapter to the existing program, following the boundary decision in `SCOPE.md` (`bridge`, `facade`), recorded in `MIGRATION_NOTES.md`. Every scope shares the build gate, so keep it green.

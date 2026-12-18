---
name: business-rule-extraction
description: Extract business rules from COBOL/PL/I/Assembler into an auditable catalog with source-line traceability and SME approval. Use for phase 3, when documenting what a legacy program does, preparing for audit or compliance review, or when asked for the rules behind a calculation, validation or eligibility decision.
disable-model-invocation: true
---

# Business-rule extraction (audit-grade)

The catalog is the contract between the business and the new system. An auditor must be able to go from any rule to the legacy lines that implement it, the person who approved it, the Java that implements it, and the test that proves it.

## Procedure per program

1. Read the copybooks the program uses first (layouts before logic), then the program. Use the `cobol-analyst` subagent for a paragraph-by-paragraph brief.
2. Find every decision the business would recognise:
   - **eligibility:** who or what qualifies
   - **calculation:** amounts, rates, rounding, accrual
   - **validation:** edits and reject codes
   - **routing:** which path or program handles a case
   - **derivation:** computed fields, status changes
   - **reporting:** totals, control counts, report content
3. For each, add a rule to `modernization/rules/programs/<PROGRAM>.json`, one file per program so parallel agents never collide (schema: `templates/rule-catalog.json`):
   - `id`: `BR-<PROGRAM>-<NNN>`. Never renumber or reuse an id.
   - `title` and `statement` in plain business language, with numbers and units, without COBOL jargon.
   - `source`: one or more `{file, start_line, end_line, paragraph}` using physical 1-based lines. Cite the data definition (tables, constants) as well as the logic.
   - `data_items` read and written.
   - `status`: always `proposed` when you create it.
   - Before writing the statement, trace every value it reads back across paragraphs to where it was last stored: the buffer it really comes from (previous reply or current request, old or new record), any commit or SYNCPOINT, early exit or re-read that runs before the decision, and what the not-found and error branches do next. Cite those lines too. Rules read from one paragraph alone are the ones that turn out wrong at generation time.
   - `open_question` for ambiguity, a suspected defect, or a hardcoded value that should become configuration.
4. Run the gate:
   ```bash
   python3 tools/trace_check.py --catalog modernization/rules --legacy legacy --matrix modernization/rules/TRACEABILITY.md --require-rules
   ```
   Fix every error (bad ids, line ranges outside the file, blank cited lines, approved without approver, a program with no rules and no `no_rules_reason`).
5. When every program in scope is done, run the `rule-auditor` subagent over the catalog and fix what it finds before anyone reviews it: citations that don't support the statement, rules that are really defects, decisions you missed.
6. Record the phase gate: `node <kit>/runner/modernize.mjs gate 3-rules`. The SME then approves, rejects or supersedes every rule, and a named human approves the phase; you never do either. The approval is refused (`trace_check.py --require-decided`) while any rule is still `proposed` or none is approved, so a phase with nothing reviewed cannot be approved by accident.

## Hard rules

- **Describe, don't repair.** If the code and any written spec disagree, the code is what runs. Quote both and record it as an open question.
- **Defects are rules too.** Y2K comparisons, truncation on MOVE, silent overflow on ADD without ON SIZE ERROR, and uninitialised fields all get a rule with an open question. Parity preserves them until a human approves a change.
- **Only humans approve.** Never set `approved` or `approved_by`. The SME does, in the file or with a reviewed PR. The one exception is the delegation in the guardrails: when the SME has delegated phase 3 to you for this run with a delegate key, you may record rule decisions with `approved_by` set to that key's registered name (`<agent>, delegated by <Name>`) and `approved_at`. `trace_check.py` refuses a delegate name that the registry doesn't hold as a delegate key for 3-rules, or whose key was revoked before `approved_at`. Rule decisions made this way are still delegated decisions: keep every `open_question` for the real SME.
- **Decided is not reviewed.** `--require-decided` makes every rule approved, rejected or superseded before the phase approval. Run the `rule-auditor` first and fix what it finds; a decision on a rule nobody traced across paragraphs is how wrong rules get approved.
- **Hardcoded tables** (rates, limits, codes in WORKING-STORAGE) become one rule each, flagged as configuration candidates.

## Worked example

`examples/batch-sample/modernization/rules/catalog.json` has six rules for a small interest batch, including a preserved Y2K defect left as `proposed` with an open question.

## With scopes
When phases 3 to 8 run per scope (`docs/PHASES.md`, "Scopes"), phase 3 fans out over the scope's owned programs only. Rule files stay one per program in `modernization/rules/programs/`, so nothing moves between scopes. The scope's gate runs `trace_check.py --programs <owned programs>` and writes the matrix to `modernization/rules/<scope>/TRACEABILITY.md`. Every owned program needs its rule file. An empty `rules` list needs a `no_rules_reason` saying why the program has no rules of its own (for example, a pure I/O wrapper), with a citation. Other scopes' rules are neither checked nor counted as orphans. The SME approves per scope.

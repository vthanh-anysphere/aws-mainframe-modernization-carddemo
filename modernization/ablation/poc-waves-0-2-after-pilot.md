# Post-wave feedback and ablation: poc after the pilot (wave-0 COACCT01 and CODATE01, wave-1 COTRTUPC, wave-2 COTRTLIC)

Filled in after the three slices that followed the COBTUPDT pilot (see `poc-wave-0-pilot.md`). The slices were
generated in parallel by three workers in separate worktrees and merged one at a time. A failure is fixed where
the next wave will learn it: in a primitive, a reference slice or a check, not only in the pull request that hit it.

## What went wrong, and where the fix lives

| Problem seen in the wave | Fixed in (primitive / reference slice / check / rule) | Change |
|---|---|---|
| No MQ request-reply skeleton: COACCT01 and CODATE01 each carry about 13 near-identical classes (queue handles, get/put loop, error queue) because slices may not share code | not fixed (slice independence is enforced by ArchUnit) | proposal: an MQ request-reply primitive in `platform` with an in-memory queue, or a reference slice for it |
| No FORMATTIME primitive, and `EditedPicture` cannot insert '-' | written in the CODATE01 slice | proposal: `platform.cobol` date and time formatting primitive |
| No PIC X primitive (spaces, LOW-VALUES, MOVE with padding and truncation) | wave-2 added `platform/cobol/Alphanumeric`; wave-1 added `platform/cobol/Intrinsics` and a slice-local `typeupdate.domain.Alphanumeric` | overlap left in place (`trim` and `upperCase` exist twice; the slice-local class repeats `spaces`, `lowValues`, `move`). Proposal: seed a PIC X primitive, and have `seed_target check` or ArchUnit flag a slice class that repeats a platform primitive's name |
| No BMS field and attribute primitive, no pseudo-conversational paging reference | written in the COTRTLIC and COTRTUPC slices (attribute bytes not modelled) | proposal: a CICS screen reference slice with COMMAREA round-trip and paging |
| No SQLCODE to SQLSTATE table: -911 (cited at `COTRTLIC.cbl:1870`, `COTRTUPC.cbl:1561`) cannot be produced by the JDBC adapters | -911 branches tested through the port with a scripted table | proposal: a cited mapping table in the data-mapping phase |
| SpotBugs EI_EXPOSE_REP2 again from the method-name heuristic (private `deleteRow`/`updateRow`) | renamed in the slice | same proposal as the pilot log: document the heuristic in the reference slice |
| Citations first used COBOL sequence numbers (columns 73-80) instead of physical lines | corrected by the worker; `trace_check` does not detect the mismatch | proposal: `trace_check` warns when a cited line's text does not contain the rule's data items |
| Four approved rules were wrong about the code (BR-COACCT01-004, BR-COACCT01-014, BR-CODATE01-010, BR-COTRTUPC-019) | rule texts corrected, phase 3 re-gated and re-approved | the generation phase is where reading the code paragraph by paragraph happens; the phase 3 audit missed all four |
| jqwik skips a `@Property` that also carries JUnit's `@DisplayName`, with no warning | removed in the slice; no such combination remains in the tree | proposal: an ArchUnit or Checkstyle rule forbidding `@DisplayName` on `@Property` methods |
| Data inconsistency: `trantype.txt:6` 'Reversal' versus `DB2LTTYP.ctl:22` 'REVERAL' | not fixed (legacy tree is read-only) | open question for the SME; the seed uses the export file |
| Parallel workers both appended to `MIGRATION_NOTES.md`, so every merge conflicted | resolved by keeping both sections | proposal: one notes file per slice |

## Ablation

| Rule or skill sentence | Did it change an agent's output this wave? | Decision |
|---|---|---|
| java-target: "Keep the legacy order of operations" | yes: all three slices keep paragraph order, including the late SYNCPOINT and the message STRING over old text | keep |
| java-target: "A missing or wrong primitive is fixed in platform.cobol" | partly: two primitives were added there, but one slice also kept a local copy | keep, and back it with a check (above) |
| java-target: "Parameterised SQL only; no PII in logs" | yes: PreparedStatement only in both Db2 slices | promote to check (as in the pilot log) |
| guardrails: "Evidence or it didn't happen ... file:line" | yes: every reproduced quirk cites a line; it is also what exposed the four wrong rules | keep |
| skill: "Test values come from the export with a citation; never invent vendor codes" | yes: no numeric MQ reason codes or CICS RESP values were invented; -911 used only with its citations | keep |
| skill: "Copy the reference slice's layer split" | yes: every slice has domain / application / adapter as in `reference.settlement` | keep; ArchUnit enforces the split already, so the sentence could shrink to a pointer |
| skill: "Refactor only after green" | no observable effect in any slice | delete candidate (second wave without effect) |
| java-target: "WORKING-STORAGE constants become typed configuration" | no (no rates or limits in these programs) | delete candidate (second wave without effect) |
| guardrails: "Generic names" | no | keep (cheap, and a regression would be hard to spot) |

Reviewed by: (awaiting human review — Vinny Thanh, repo owner)

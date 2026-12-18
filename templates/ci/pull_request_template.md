## Evidence

Declared before the code was written. CI checks these rows (`tools/evidence_check.py`) and that each artifact exists.

| Kind | Artifact | What it must show |
|---|---|---|
| parity-diff | modernization/parity/report.md | <cases byte-identical; no diff artifacts> |
| rule-traceability | modernization/rules/TRACEABILITY.md | <rule ids cited in code and tests> |

## Scope

Wave / scope: <wave-N, scope>. Programs: <...>. Rules: <BR-...>.

## Target memory touched

Primitive, reference slice or check changed in this PR, and why (a fix that belongs there, not only here): <none / ...>

## Open questions for a human

Suspected legacy defects reproduced on purpose, ambiguous rules: <none / BR-... in migrated/MIGRATION_NOTES.md>

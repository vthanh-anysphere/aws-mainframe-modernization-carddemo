# Evidence: <wave or pull request>

Written before any code. The reviewer accepts the change on these artifacts, not on the diff.
`tools/evidence_check.py` checks the declaration (phase 6 gate) and that every artifact exists (phase 7 gate, CI).

| Kind | Artifact | What it must show |
|---|---|---|
| parity-diff | modernization/parity/report.md | <cases that must be byte-identical; expected diff artifacts: none> |
| rule-traceability | modernization/rules/TRACEABILITY.md | <rule ids that must each be cited in main code and in a test> |

Kinds: `parity-diff`, `rule-traceability`, `statechart`, `edge-case-summary`, `property-tests`, `guardrail-scan`.
Posting, settlement, restart/checkpoint and rounding-allocation logic also declares a `statechart`
(copy templates/statechart.md to modernization/statecharts/<flow>.md) and a `property-tests` row naming the invariants.
Keep artifacts outside the evidence folder: every `.md` in it is read as a declaration.

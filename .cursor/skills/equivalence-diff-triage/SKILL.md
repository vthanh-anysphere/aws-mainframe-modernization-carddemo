---
name: equivalence-diff-triage
description: Triage a failing parity diff between legacy golden output and migrated Java output. Covers reading diff -u, byte-level inspection, and the high-frequency failure modes (rounding, edited PIC formatting, spacing quirks, trailing whitespace, dates, ordering, control totals). Use when tools/parity.py reports a divergence or output "looks right" but does not match.
---

# Equivalence diff triage

Generalised from the internal COBOL-to-Java demo's triage skill (see NOTICE.md).

The golden output and legacy source are the answer key. When the Java disagrees, the Java is wrong.

## 1. Read the diff

In `tools/parity.py` and `diff -u golden actual` output, `-` lines are golden (the target) and `+` lines are the Java output. Work the first hunk only, because later hunks are usually cascade damage. Re-run after every fix.

If two lines look identical, get the byte-level truth:

```bash
diff <(cat -e golden/<case>/<file>) <(cat -e migrated-out/<case>/<file>) | head
cmp -l golden/<case>/<file> migrated-out/<case>/<file> | head
```

## 2. Classify

| Symptom | Mode | Fix in |
|---|---|---|
| Off by exactly one cent | Rounding: ROUNDED = HALF_UP, no ROUNDED = truncate; an intermediate double; rounding at the wrong step | calculation service |
| Right number, shifted columns | Edited PIC width or zero suppression | formatter |
| One space instead of two (or the reverse) | `Z9.99`-style suppression leaves a leading space | formatter |
| `cat -e` shows spaces before `$` | Trailing whitespace: line-sequential strips it, FB keeps it | writer |
| `1985` or `2085` instead of `85` | Invented century | formatter |
| Right lines, wrong order | HashMap or sort | loader / service |
| Control totals wrong, detail right | A skip path also skipped a counter | service |
| Big numbers wrong, small right | Truncation on MOVE to a smaller PIC | calculation service |
| Negative shows positive | Unsigned receiving field drops the sign | calculation / formatter |

## 3. Fix and record

Make the smallest change in the migrated code that resolves the first divergence. If the fix reproduces a legacy defect, add or update a note in `migrated/MIGRATION_NOTES.md` with the rule id. Re-run parity. If a diff survives two attempts, hand it to the `equivalence-debugger` subagent with the exact hunk and byte offsets.

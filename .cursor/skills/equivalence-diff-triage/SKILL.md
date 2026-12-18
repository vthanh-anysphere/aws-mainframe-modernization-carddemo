---
name: equivalence-diff-triage
description: Triage a failing parity diff between legacy golden output and migrated Java output. Covers reading diff -u, byte-level inspection, and the high-frequency failure modes (rounding, edited PIC formatting, spacing quirks, trailing whitespace, dates, ordering, control totals). Use when tools/parity.py reports a divergence or output "looks right" but does not match.
---

# Equivalence diff triage

Generalised from the internal COBOL-to-Java demo's triage skill (see NOTICE.md).

The golden output and legacy source are the answer key. When the Java disagrees, the Java is wrong.

## 1. Read the diff

In `tools/parity.py` and `diff -u golden actual` output, `-` lines are golden (the target) and `+` lines are the Java output. Work the first hunk only, because later hunks are usually cascade damage. Re-run after every fix.

`tools/parity_run.py` writes the byte-level truth next to the report: `diffs/<case>/<file>.bytes.txt` (record, offset, golden and migrated bytes) and, with a layout, `.fields.txt` (which COBOL field and PIC differ). Start from the first line of `.fields.txt` when it exists.

## 2. Classify

| Symptom | Mode | Fix in |
|---|---|---|
| Off by exactly one cent | Wrong `CobolRounding` (ROUNDED vs truncation), rounding at the wrong step | the slice's domain rule |
| Right number, shifted columns | Edited PIC width or zero suppression | the `EditedPicture` pattern, or `EditedPicture` itself |
| One space instead of two (or the reverse) | `Z9.99`-style suppression leaves a leading space | `EditedPicture` |
| Trailing spaces differ at end of record | Line-sequential strips them, FB keeps them | `RecordFiles.TrailingSpaces` |
| `1985` or `2085` instead of `85` | Invented century | `CobolDates` window |
| Last byte of a number differs (`{` vs `0`, `}` vs `-`) | Zoned sign convention | `ZonedDecimal.Convention` |
| Right lines, wrong order | Sort or collation (EBCDIC sorts digits after letters) | use case / `Ebcdic.collation` |
| Control totals wrong, detail right | A skip path also skipped a counter | use case |
| Big numbers wrong, small right | Truncation on MOVE to a smaller PIC | `PicNumber` of the receiving field |
| Negative shows positive | Unsigned receiving field drops the sign | `PicNumber` of the receiving field |

When the fix belongs in a primitive (`platform.cobol`), fix it there with a test: every slice that uses it gets the fix, and the post-wave review records it.

## 3. Fix and record

Make the smallest change in the migrated code that resolves the first divergence. If the fix reproduces a legacy defect, add or update a note in `migrated/MIGRATION_NOTES.md` with the rule id. Re-run parity. If a diff survives two attempts, hand it to the `equivalence-debugger` subagent with the exact hunk and byte offsets.

# COBOL semantics to Java: the traps

Adapted and generalised from the "PIC clauses and formatting traps" reference in the internal COBOL-to-Java demo (see NOTICE.md).

## Storage PICs

| PIC | Meaning | Java |
|---|---|---|
| `9(7)V99` (DISPLAY) | 9 zoned digits, implied decimal point, unsigned | `new BigDecimal(digits).movePointLeft(2)` |
| `S9(7)V99 COMP-3` | packed decimal, sign nibble, 2 implied decimals | `BigDecimal` scale 2 (decode packed on file I/O) |
| `S9(4) COMP` | binary halfword | `short`/`int` |
| `9(6)` date | YYMMDD, no century | keep two-digit fields; don't build `LocalDate` with an invented century |
| `X(3)` | space-padded | `'CD '` has a trailing space: compare padded or trim both sides consistently |

Nothing in a data file marks the implied decimal point. Only the copybook does.

## Arithmetic

- `COMPUTE X ROUNDED = ...` rounds half away from zero, which is `RoundingMode.HALF_UP` in BigDecimal (magnitude-based). Without `ROUNDED`, COBOL **truncates** to the receiving scale (`RoundingMode.DOWN`).
- The receiving field's PIC decides precision and truncation. A MOVE or COMPUTE into `9(5)V99` silently drops high-order digits unless `ON SIZE ERROR` is coded. Reproduce this (and flag it).
- Intermediate precision follows compiler rules (ARITH(COMPAT) vs ARITH(EXTEND)). When a cent is off, compute in BigDecimal with generous scale and round once at the receiving field.
- An unsigned receiving field drops the sign: a negative value moved to `9(7)V99` becomes positive.

## Edited PICs (report formatting)

- `ZZ,ZZZ,ZZ9.99`: 13 characters, right-aligned, commas suppressed with leading zeros, units digit never suppressed (zero prints `0.00`), no sign.
- `Z9.99`: a value under 10 leaves a leading space, so "RATE AT  3.50" has two spaces. Reproduce it.
- `ZZZ9`: 4 characters, zero-suppressed except the units digit.
- `-ZZ9.99` / `ZZ9.99CR` / `ZZ9.99DB`: sign position matters. Implement each edit pattern exactly and unit-test it.
- Format digits first, then pad to the field width. Wrong columns almost always mean a wrong width, not a wrong number.

## Files and records

- GnuCOBOL and most line-sequential writers strip trailing spaces. Mainframe RECFM=FB keeps them. Match the golden file, not your assumption.
- `WRITE ... AFTER ADVANCING` and ASA carriage control add a first-column control character in mainframe reports.
- Fixed-width records: slice by byte offsets from the copybook (`tools/copybook_to_ddl.py` prints offsets). Decode EBCDIC with the right code page (for example IBM-037 or IBM-1140) before slicing text.

## Control flow and state

- `PERFORM A THRU B` runs every paragraph between A and B, including ones you didn't expect.
- `GO TO` out of a PERFORM range and fall-through into the next paragraph are behaviour. Map paragraphs first, then restructure.
- `ALTER` rewrites GO TO targets at run time. Treat it as a state machine.
- The COMMAREA/LINKAGE section is shared mutable state. Make each field an explicit input or output.
- `INITIALIZE` sets numerics to zero and alphanumerics to spaces, but does not touch FILLER.

## Ordering and skips

- Output order is file order or key order. No sorting unless the program SORTs.
- A skipped record often still increments a counter. A wrong control total usually means a `continue` skipped a counter too.

# COBOL semantics to Java: the traps

Adapted and generalised from the "PIC clauses and formatting traps" reference in the internal COBOL-to-Java demo (see NOTICE.md). Each trap names the `platform.cobol` type that handles it; when a trap is not handled there, extend the primitive and its test.

## Storage PICs

| PIC | Meaning | Primitive |
|---|---|---|
| `9(7)V99` (DISPLAY) | 9 zoned digits, implied decimal point, unsigned | `PicNumber.of("9(7)V99")`, `ZonedDecimal` |
| `S9(7)V99 COMP-3` | packed decimal, sign nibble, 2 implied decimals | `PackedDecimal` (C/D/F signs) |
| `S9(4) COMP` | binary halfword, big-endian | `BinaryNumber` |
| `9(6)` date | YYMMDD, no century | `CobolDates.fromYymmdd` with the approved `CenturyWindow`; never an invented century |
| `X(3)` | space-padded | `FixedRecord.text` keeps the padding: `'CD '` has a trailing space |

Nothing in a data file marks the implied decimal point. Only the copybook does. Zoned signs differ by platform (EBCDIC zone, ASCII overpunch, separate sign): pick the `ZonedDecimal.Convention` the golden files use.

## Arithmetic

- `ROUNDED` rounds half away from zero: `CobolRounding.NEAREST_AWAY_FROM_ZERO`. Without `ROUNDED`, COBOL truncates to the receiving scale: `CobolRounding.TRUNCATION`. `ROUNDED MODE` maps one-to-one onto the other constants.
- The receiving field's PIC decides precision: `PicNumber.store` drops high-order digits like a MOVE or COMPUTE without `ON SIZE ERROR`; `storeOnSizeError` throws where the source codes `ON SIZE ERROR`. Reproduce the truncation and flag it.
- Intermediate precision follows compiler rules (ARITH(COMPAT) vs ARITH(EXTEND)). When a cent is off, compute with generous scale and round once at the receiving field.
- An unsigned receiving field drops the sign: `PicNumber.store` into `9(7)V99` keeps the magnitude.
- `DIVIDE` by zero without `ON SIZE ERROR` depends on the compiler and its options (abend, or the receiver left unchanged): `PicNumber.quotient` raises `SizeErrorException` so the caller reproduces what the golden run shows.

## Edited PICs (report formatting)

`EditedPicture.of("ZZ,ZZZ,ZZ9.99")` formats like a MOVE to an edited field (Z, *, comma, period, B, 0, /, fixed and floating + - $, CR, DB), with its length.
- `Z9.99`: a value under 10 leaves a leading space, so "RATE AT  3.50" has two spaces.
- Wrong columns almost always mean a wrong width, not a wrong number.

## Files and records

- Line-sequential writers often strip trailing spaces; RECFM=FB keeps them: `RecordFiles.TrailingSpaces`. Match the golden file.
- `WRITE ... AFTER ADVANCING` and ASA carriage control add a first-column control character in mainframe reports.
- Fixed-width records: `RecordLayout` with the copybook's byte offsets (`tools/copybook_to_ddl.py` prints them). Decode EBCDIC with the right code page (`Ebcdic.CP037`, `Ebcdic.CP1047`, or another `Charset` such as IBM01140).
- EBCDIC sorts digits after letters: a SORT or key order on EBCDIC data uses `Ebcdic.collation`.

## Control flow and state

- `PERFORM A THRU B` runs every paragraph between A and B, including ones you didn't expect.
- `GO TO` out of a PERFORM range and fall-through into the next paragraph are behaviour. Map paragraphs first, then restructure.
- `ALTER` rewrites GO TO targets at run time. Treat it as a state machine.
- The COMMAREA/LINKAGE section is shared mutable state. Make each field an explicit input or output (the settlement reference slice's request and reply).
- `INITIALIZE` sets numerics to zero and alphanumerics to spaces, but does not touch FILLER.

## Ordering and skips

- Output order is file order or key order. No sorting unless the program SORTs.
- A skipped record often still increments a counter. A wrong control total usually means a `continue` skipped a counter too.

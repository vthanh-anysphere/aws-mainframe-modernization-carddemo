# PL/I and Assembler notes

## PL/I to Java

- `FIXED DECIMAL(p,q)` is `Money`/`PicNumber` with scale q (packed on files: `PackedDecimal`); `FIXED BINARY(15/31/63)` is `short`/`int`/`long` (`BinaryNumber` on files).
- `FLOAT` (IBM hexadecimal or binary floating point) has no exact decimal equivalent and the build bans `double`/`float`: record it as an open question; a human decides between a dedicated primitive that reproduces the legacy format bit for bit and an approved conversion to decimal.
- `CHAR(n)` is fixed-length and padded; `CHAR(n) VARYING` maps to `String`. `BIT(n)` maps to a `boolean` or `BitSet`.
- `ON` conditions (`ON ENDFILE`, `ON CONVERSION`, `ON SIZE`) are non-local control flow. Model them as explicit checks or exceptions and keep the order of side effects.
- `BASED` and `POINTER` structures overlay storage like REDEFINES. Map them through the same discriminator approach.
- PL/I `%INCLUDE` members are treated like copybooks by `tools/inventory.py`.

## Assembler (HLASM) to Java

- Most application Assembler is small utilities: date conversion, label and record handling, bit manipulation, fast table lookup. Port these to a small, heavily unit-tested Java library. Derive the tests from golden input/output pairs, not from reading registers.
- Packed-decimal instructions (`AP`, `SP`, `MP`, `DP`, `ZAP`, `ED`, `EDMK`) map to `PackedDecimal` and `Money` plus the exact `EditedPicture` pattern.
- Anything that touches system control blocks, SVCs or authorized services is not application logic. Record it as a platform dependency to replace, not to translate.
- Linkage: R1 points to the parameter list and R15 holds the return code. Mirror that as a method signature plus a result record.

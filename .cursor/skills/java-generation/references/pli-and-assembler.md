# PL/I and Assembler notes

## PL/I to Java

- `FIXED DECIMAL(p,q)` maps to `BigDecimal` with scale q; `FIXED BINARY(15/31/63)` to `short`/`int`/`long`; `FLOAT` stays floating point only if the legacy program uses it (and gets flagged).
- `CHAR(n)` is fixed-length and padded; `CHAR(n) VARYING` maps to `String`. `BIT(n)` maps to a `boolean` or `BitSet`.
- `ON` conditions (`ON ENDFILE`, `ON CONVERSION`, `ON SIZE`) are non-local control flow. Model them as explicit checks or exceptions and keep the order of side effects.
- `BASED` and `POINTER` structures overlay storage like REDEFINES. Map them through the same discriminator approach.
- PL/I `%INCLUDE` members are treated like copybooks by `tools/inventory.py`.

## Assembler (HLASM) to Java

- Most application Assembler is small utilities: date conversion, label and record handling, bit manipulation, fast table lookup. Port these to a small, heavily unit-tested Java library. Derive the tests from golden input/output pairs, not from reading registers.
- Packed-decimal instructions (`AP`, `SP`, `MP`, `DP`, `ZAP`, `ED`, `EDMK`) map to BigDecimal plus the exact edit pattern.
- Anything that touches system control blocks, SVCs or authorized services is not application logic. Record it as a platform dependency to replace, not to translate.
- Linkage: R1 points to the parameter list and R15 holds the return code. Mirror that as a method signature plus a result record.

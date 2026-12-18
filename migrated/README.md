# Target project

Seeded into `paths.migrated` by `tools/seed_target.py seed` before the first wave. The code here is
what agents copy, so it is the main guidance; the checks keep it that way.

| Package (under the base package) | What | Copy it when |
|---|---|---|
| `platform.cobol` | `Money`, `PicNumber`, `CobolRounding`, `ZonedDecimal`, `PackedDecimal`, `BinaryNumber`, `Ebcdic`, `RecordLayout`/`FixedRecord`/`RecordFiles`, `CobolDates`, `EditedPicture`, `@BusinessRule` | Always use; never re-implement. Fix a hazard here once. |
| `reference.latefee` | Batch slice: fixed-width file in, rules, fixed-width file and edited report out, control totals | Migrating a batch program |
| `reference.settlement` | Online slice: COMMAREA-style request/reply, state machine, ports, REST adapter | Migrating a CICS/IMS transaction |
| `<slice>.domain` / `.application` / `.adapter` | Rules and types / use cases and ports / files, web, database, Spring wiring | Every business slice |
| `shared` | The foundation scope's contracts, usable by every slice | Shared copybooks and stores |

The reference slices start only with the Spring profile `reference`; production never enables it.

## Checks (`mvn verify`; all fail the build, none can be suppressed)

- `javac -Xlint:all -Werror`
- Checkstyle (`config/checkstyle/`): no suppression markers of any tool, no `double`/`float` or float literals in `src/main`
- ArchUnit (`architecture/ArchitectureTest`): layers, framework-free domain/application, independent slices, no static mutable state or WORKING-STORAGE classes, no floating point in core, rounding only through `CobolRounding`, defined iteration order, no hidden clock or randomness, no stdout
- jqwik properties and stateful tests for the primitives and both slices
- SpotBugs

`tools/seed_target.py check` fails when a primitive, a reference slice, an ArchUnit rule or one of these build settings disappears.

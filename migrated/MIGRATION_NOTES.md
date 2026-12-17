# Migration notes: CardDemo POC (scopes `shared` and `poc`)

Java 21, Spring Boot 3.3, Maven, PostgreSQL 16 with Flyway (V1-V3), base package `com.example.modernization`. One artifact: `java -jar carddemo-migrated.jar --job=MNTTRDB2 ...` runs the batch job and exits with its return code; without `--job` it serves the CICS facade over HTTP.

## Packages
| Package | Legacy | Scope |
|---|---|---|
| `common` | COBOL semantics helpers (`Cobol`), `@BusinessRule` | - |
| `shared.record` | COCOM01Y (`CardDemoCommArea`), CVACT01Y (`AccountRecord`), DCLTRTYP (`TransactionTypeRow`) | shared |
| `shared.account` | ACCTDATA KSDS read access (`AccountRepository`) | shared |
| `facade` | CICS pseudo-conversation contract, controller, legacy navigation port | poc |
| `poc.db` | Db2 SQLCODE mapping | poc |
| `poc.cobtupdt` | COBTUPDT + job MNTTRDB2 | poc |
| `poc.cotrtlic` | COTRTLIC (transaction CTLI) | poc |
| `poc.cotrtupc` | COTRTUPC (transaction CTTU) | poc |
| `poc.mq` | COACCT01 (CDRA), CODATE01 (CDRD) | poc |

## CICS facade contract (one convention for every screen program)
`facade.CicsContract` is the only request/response shape for migrated CICS programs. This fixes round-3 finding R3-14, where two generators each invented a different field-attribute encoding.
- **Request:**
  - `transactionId` and `aid` (ENTER, CLEAR, PA1-PA3, PF1-PF24 as typed).
  - `commarea` (`CardDemoCommArea`, null on first entry, as EIBCALEN = 0).
  - `programState`: the program's own COMMAREA extension, as a map.
  - `fields`: map field name without the I/O suffix -> value as received.
- **Response:**
  - `ending`: RETURN_TRANSID, XCTL, END or ABEND.
  - `nextTransactionId`, `xctlProgram`, `mapset`/`map`.
  - `commarea` and `programState`.
  - `fields`: name -> value, BMS attribute words, BMS colour, cursor flag.
  - `text` (SEND TEXT) and `abendCode`.
- **Boundary navigation:** an XCTL to a program outside the scope (COADM01C) is returned with `ending=XCTL`; the screen layer passes it to `facade.LegacyNavigation`. That is boundary decision `facade` in `modernization/scopes/poc/SCOPE.md`.

## Products below deep kit support (decided before coding)
| Program | Product | Treatment |
|---|---|---|
| COACCT01, CODATE01 | IBM MQ (partial) | Target: a `poc.mq.MessageQueue` port (get with wait, put, commit, backout) with an in-memory adapter for tests. The production adapter is Spring JMS against the target broker (IBM MQ JMS client or the cloud broker); it is not built in the POC. Queue names stay as in the legacy code (CARD.DEMO.REPLY.ACCT, CARD.DEMO.REPLY.DATE, CARD.DEMO.ERROR; input queue from the trigger message) and become configuration. MQ constants come from copybooks missing from the export (CMQ*), so message descriptor details stay open questions on the rules. |
| COBTUPDT | Db2 (deep) via DSN RUN | Spring JDBC on PostgreSQL. A savepoint per statement keeps Db2 statement atomicity; commit at normal end as DSN RUN does. |
| (none in the POC) | LE callable services, Assembler | Not used by poc programs. |

## SQLCODE mapping
`poc.db.Db2SqlCodes`: zero rows on UPDATE/DELETE -> +100; 23505 -> -803; 23503 -> -532; 40001/40P01/55P03/57014 -> -911; anything else -> -999. Messages that print other negative codes cannot match Db2 byte for byte.

## Suspected defects reproduced, not fixed
| Rule | Behaviour kept |
|---|---|
| BR-COBTUPDT-003, -010 | "9999-ABEND" only sets RC 4; processing continues |
| BR-COBTUPDT-009 | the 80-character message buffer is never cleared, so a short message keeps the tail of an earlier long one |
| BR-COBTUPDT-004 | descriptions stored padded to 50 characters |
| BR-COBTUPDT-012 | after a failed OPEN the legacy program would read an unopened file (likely a loop); the Java logs `OPEN FILE NOT OK` and processes no records. Divergence recorded here; not measured |

## Per-program notes
Decisions, reproduced defects, unreproducible parts and assumptions for the online programs are in `notes/COTRTLIC.md`, `notes/COTRTUPC.md` and `notes/MQ.md`. The MQ code returns placeholder condition and reason codes only, because the CMQ* copybooks are not in the export.

## Rule catalog corrections found while coding
Corrected in `modernization/rules/programs/` (rules stay proposed): BR-COTRTUPC-018 (a changed code on the not-found prompt is looked up again, without the 2-digit conversion), BR-COACCT01-013 and BR-CODATE01-009 (every processed message is committed by the next loop pass), and the line citations in the BR-COACCT01-015 and BR-CODATE01-011 open questions. The other points in the per-program notes are nuances for the SME review and are not yet in the catalog.

## Assumptions
- Tests run against an embedded PostgreSQL 16.4 (zonky) migrated by the same Flyway scripts; no H2.
- Connection settings come from `SPRING_DATASOURCE_*`; in the target platform the password comes from the managed secret store and the service uses workload identity.

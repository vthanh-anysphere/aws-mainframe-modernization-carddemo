# CardDemo POC run: kit `f2208fe`, branch `kit-poc-run-2026-12-17`

_Unattended run on Dec 17, 2026, roughly 12:00 to 12:45 AM MST by commit times. Draft [PR #2](https://github.com/vthanh-anysphere/aws-mainframe-modernization-carddemo/pull/2) on the CardDemo fork. Kit findings are in `docs/kit-evaluation.md`, round 3._

## Outcome
- **Phases 0 to 7 all passed their gates, and every human gate is approved.** The agent approved them as delegated approver, recorded `--by "agent (delegated by repo owner, POC run)"`. Phase 8 is n/a for a POC.
- **Scope**: `poc` = `app/app-vsam-mq` + `app/app-transaction-type-db2`. That is 5 programs and 3,924 LOC (COACCT01, CODATE01, COBTUPDT, COTRTUPC, COTRTLIC). A `shared` foundation scope carries the account record.
- **Java**: Spring Boot 3.5.16 on Java 21 with PostgreSQL 16 through Flyway. 153 tests, 0 failures: 15 skip without a database, and all 153 run against PostgreSQL 16.16.
- **Parity: 9/9 measured cases byte-for-byte, no normalisations. That covers 1 of 5 programs and 4 of 33 approved rules. 11 cases are not measured.** The kit's 100% headline only counts measured cases; read it with the "What wasn't measured" section.
- The legacy tree is unchanged: `git diff main -- app` is empty. No secrets are in files; database access is local peer/trust auth on 127.0.0.1 only.

## Setup
- New branch `kit-poc-run-2026-12-17` from `main`; no earlier branch reused.
- Kit snapshot: `vthanh-anysphere/cobol-modernization-package` main `f2208fe`.
  - `git clone` still fails (private repo, F1), so the tree was rebuilt through the GitHub connector with every blob SHA verified.
  - `examples/carddemo/` was never fetched, so there was nothing to delete and nothing from it was read.
  - Two `examples/batch-sample/bin/` scripts were read through the connector for reference only and not written to disk.
- Install: `bash bin/bootstrap.sh --target /workspace`, `paths.legacy=app`. One follow-up commit ignores `__pycache__` (B9 still partly open).
- Knowledge sources: `knowledge.py init --none "POC run: no external sources by request"`, so there are 0 claims.
- Tools added to the VM: GnuCOBOL 3.1.2, Maven 3.8.7, JDK 21, PostgreSQL 16.16, and Open-COBOL-ESQL 1.4.0 (built from source, commit `e116b6a`; see phase 7).

## Progress per phase
| Phase | Outcome | Key artifact |
|---|---|---|
| 0 readiness | gate passed | `modernization/readiness.md` |
| 1 inventory | gate passed first time: 4,039 cited facts, 15 items explained, 9 tech gaps, 14 sections | `modernization/inventory/FINDINGS.md` |
| 2 graph | gate passed, approved; re-approved after adding a navigation target scope.py missed | `modernization/graph/WAVES.md`, `dynamic_targets.json` |
| Scopes | `poc` and `shared` defined, gated, approved | `modernization/scopes/poc/{SCOPE,BOUNDARY}.md` |
| 3 rules (poc) | 119 rules, `trace_check` 0 errors; 33 approved, 86 proposed with open questions | `modernization/rules/programs/*.json`, `rules/poc/TRACEABILITY.md` |
| 4 data (shared, poc) | Flyway V1 `account` (NUMERIC(12,2), CVACT01Y layout) and V2 `transaction_type` + category (FK ON DELETE RESTRICT); applied on PG 16.16 | `modernization/data/*/DATA_MAPPING.md` |
| 5 harness (poc) | First pass: 0 goldens. Revised in phase 7: 9 goldens from the real legacy program, 11 not measured | `modernization/parity/poc/HARNESS.md`, `cases.json` |
| 6 generate (shared, poc) | Gate passed; 153 tests green with and without PostgreSQL | `migrated/`, `migrated/MIGRATION_NOTES.md` |
| 7 verify (poc) | Gate passed: parity 9/9, traceability 0 errors | `modernization/parity/poc/report.md`, `EXCEPTIONS.md` |
| 8 cutover | n/a (proof of concept) | - |

Phase details worth knowing:
- **Phase 1.** I fixed my draft's CA-7 note. OPENFIL and WAITSTEP are real CA-7 triggers; only the MNTTRDB2 edge is borrowed from Control-M (kit finding R3-1).
- **Phase 2.** `scope.py` ignores the inventory's candidate lists for dynamic XCTL, so it missed COTRTLIC → COADM01C. I added the resolution to `dynamic_targets.json` with citations, re-gated and re-approved.
- **Phase 3.** Five analyst subagents wrote one catalog per program. I spot-checked citations. Only rules with no open question were approved.
  - During phase 6 the COTRTUPC generator showed BR-COTRTUPC-014 was misdescribed. On the not-found screen any non-blank code is re-read without the code edit: `COTRTUPC.cbl` lines 663-673 store the code before lines 698-707 compare against it.
  - The statement was corrected (same id, still proposed), and phase 3 was re-gated and re-approved.
- **Phase 6.** Three generator subagents ran in parallel, one per wave or program group, each in its own Maven build directory. They found no defect in the approved rules beyond BR-COTRTUPC-014.

## Scope and why
`tools/scope.py close` on each candidate module:

| Candidate | Programs | LOC | Boundary items | Notes |
|---|---|---|---|---|
| app-vsam-mq | 2 | 909 | 1 | CICS + MQ |
| app-transaction-type-db2 | 3 | 3,015 | 3 | CICS + Db2, one Db2 batch |
| app-authorization-ims-db2-mq | 8 | 3,147 | - | IMS DB, high complexity |
| core app | 33 | 15,908 | - | - |

The brief asked for the two smallest and simplest apps, so the first two were chosen. The kit's "prefer a batch slice" advice conflicts with choosing by size; that is recorded as friction R3-12.

Boundary decisions in `scopes/poc/BOUNDARY.md`:

| Item | Decision | Rationale |
|---|---|---|
| ACCTDATA (VSAM, read by COACCT01) | legacy-system-of-record | Owned by the core app; the POC reads it through a port and never writes it |
| TRANTYPE.PS lineage-out | feed-legacy | Unloads feed core batch; the POC keeps the Db2-shaped table so the feed can be produced |
| TRANCATG.PS lineage-out | feed-legacy | Same as above |
| COTRTUPC → COADM01C navigation | facade | Admin menu is outside the scope; the REST reply says XCTL COADM01C |
| COTRTLIC → COADM01C navigation | facade | Same; added after phase 2's correction |

## Approvals (all `--by "agent (delegated by repo owner, POC run)"`)
| Gate | Approved (MST, Dec 17) | One-line rationale |
|---|---|---|
| 2-graph (first) | 12:03 AM, later cleared | Waves follow calls and the CA-7/Control-M union with no conflicts. Both dynamic menu targets are resolved with citations. All 23 below-deep programs have a treatment. The slice is named with its parity risk. |
| 2-graph (current) | 12:03 AM | Re-approved after adding the COTRTLIC CDEMO-TO-PROGRAM resolution (COADM01C, COTRTUPC) that scope.py missed; the plan is otherwise unchanged. |
| scope `poc` definition | 12:04 AM | The two smallest apps by scope.py closure. All 5 boundary items are decided with rationale. That parity is largely not measurable is stated up front. |
| scope `shared` definition | 12:04 AM | Generated foundation closure (20 copybooks, ACCTDATA) with no boundary items; it matches the phase 2 shared contracts poc uses. |
| 3-rules `poc` (first two) | 12:10 AM, both cleared | Citations spot-checked; 119 rules trace cleanly. The first note miscounted 39/80, and was superseded by a 33/86 note. |
| 3-rules `poc` (current) | 12:22 AM | Re-approved after correcting BR-COTRTUPC-014, which stays proposed with its open question. Still 33 approved and 86 proposed; trace_check 0 errors. |
| 4-data `shared` | 12:11 AM | The account table matches the CVACT01Y byte layout with exact NUMERIC(12,2). V1 applies cleanly on PG 16.16. Unmapped copybooks are deferred with reasons. |
| 4-data `poc` | 12:11 AM | Tables, primary keys and the RESTRICT FK come from the Db2 DDL. V2 is applied and the FK verified on PG 16.16. Padding and collation decisions keep legacy behaviour. |

Phases 0, 1, 5, 6 and 7 have no human gate in the kit (`human_gate: false`). Nothing was approved that failed its gate. The 86 proposed rules were not approved: each has an open question for a real SME, and the Java keeps the legacy behaviour bug for bug.

## Parity results
- Command: `bin/run-legacy.sh poc` (goldens), then the phase 7 gate: `bin/run-migrated.sh`, `parity.py --cases 'poc-*' --threshold 95`, `trace_check.py --code`.
- **Functional parity 100% (9/9 cases); record parity 100% (80/80 records); normalisations: none.**
- Cases, all job MNTTRDB2 / COBTUPDT: add, update, add-delete, comment, invalid-action, blank-action, empty-input, unvalidated-code, mixed. Each compares `SYSTSPRT.txt` (DISPLAY output) and `RETURN-CODE.txt`.
- **How the goldens were made** (`bin/run-legacy.sh`, recipe `mnttrdb2-ocesql`):
  - The unmodified `COBTUPDT.cbl` is copied (hash checked) to a temp directory and precompiled with Open-COBOL-ESQL 1.4.0.
  - It is compiled with `cobc -std=ibm -x` together with `bin/legacy/DSNRUN.cbl`, which stands in for `DSN SYSTEM(DAZ1) / RUN PROGRAM(COBTUPDT)` (connect, then CALL).
  - It runs against a fresh PostgreSQL database. That database is built by running `ddl/TRNTYPE.ddl` and `ctl/DB2LTTYP.ctl` unmodified, plus a one-row `SYSIBM.SYSDUMMY1`.
  - INPFILE is fixed 53-byte records, as in the FD.
- **Migrated side**: `bin/run-migrated.sh` gives each case a fresh database. Flyway builds the schema, then the same `.ctl` seed runs through `CARDDEMO.*` updatable views, and then `java -jar … --carddemo.job=MNTTRDB2`.
- **Phase 7 fixed only the migrated code and harness.** The Java job runner read newline-separated lines, but the legacy file is fixed-length records; the runner now reads 53-byte records. `run-migrated.sh` was moved to `inputs/case.json`, because `parity.py` compares every top-level file. No golden or legacy file was edited.

### Flagged for morning review
1. **Harness adaptation, not a normalisation:**
   - The DCLGEN `DCLTRTYP` is compiled with its `EXEC SQL DECLARE TABLE` block commented out (in a temp copy), because ocesql can't parse it. In Db2 it only drives precompile-time checks, and the host-variable layout is unchanged.
   - The diff is recorded in `modernization/parity/poc/evidence/mnttrdb2-build.txt`.
2. **RETURN-CODE after SQL.**
   - Under ocesql every SQL statement's generated CALL resets RETURN-CODE, so "error record, then any SQL" ends with RC 0. The first capture showed exactly this (`evidence/ocesql-return-code-probe.txt`).
   - Db2's DSNHLI behaviour is unknown. The Java keeps 4 (BR-COBTUPDT-008).
   - I moved error records to the end of the measured cases and recorded the question as not-measured case `poc-mnttrdb2-rc-after-error`.
3. **Generator choices the legacy can't settle:**
   - COBTUPDT: when INPFILE fails to open, legacy loops forever; the Java writes `OPEN FILE NOT OK` and RC `ABEND`.
   - COACCT01: the close loop is capped at 32 attempts (emulating AICA); non-numeric account digits are handled as on a mainframe; the first receive buffer is assumed to be spaces.
   - MQ port: no rollback.
   - COTRTUPC: the Db2 error text uses the PostgreSQL message.
   - COTRTLIC: the DSNTIAC text is assumed as "DSNTIAC CD12".

## What wasn't measured (11 cases)
| Case | Why |
|---|---|
| poc-ctli-list, poc-ctli-delete (COTRTLIC) | CICS translator and runtime (EXEC CICS, BMS) plus Db2 |
| poc-cttu-add, poc-cttu-update (COTRTUPC) | CICS + Db2 |
| poc-cdra-account-inquiry (COACCT01) | CICS RETRIEVE/READ FILE + IBM MQ (CMQ* copybooks not in the export) |
| poc-cdrd-date-inquiry (CODATE01) | CICS ASKTIME/FORMATTIME + IBM MQ |
| poc-tranextr-unload | Db2 utility DSNTIAUL |
| poc-mnttrdb2-not-found | ocesql returns SQLCODE 0 for a zero-row UPDATE/DELETE where Db2 returns +100 (`evidence/ocesql-sqlcode-probe.txt`) |
| poc-mnttrdb2-sql-error | Db2-specific negative SQLCODEs and statement-level rollback (PostgreSQL aborts the whole transaction) |
| poc-mnttrdb2-rc-after-error | See morning review item 2 |
| poc-mnttrdb2-open-failure | Legacy does not terminate |

Approved rules without a measured case: 29 of 33. That includes BR-COBTUPDT-006 (not found) and every COTRTLIC, COTRTUPC, COACCT01 and CODATE01 rule. They have rule-derived unit tests in the Java, which are not parity. End-of-run table contents are not compared either: ocesql leaves the transaction uncommitted at STOP RUN.

## The migrated app running
- The demo client in `modernization/demo/` lays out the legacy BMS maps from their `POS`/`LENGTH`/`INITIAL` macros and drives `POST /api/cics/CTLI` and `/CTTU`. It follows 3270 rules: FSET and MDT fields are sent, and other fields are left out.
- To run it: `python3 modernization/demo/server.py` (port 8093, proxies to the app on 8092), then open `http://127.0.0.1:8093/terminal.html`.
- The app was left running in tmux session `ctli-app` against `carddemo_poc`, seeded from `DB2LTTYP.ctl` and `DB2LTCAT.ctl`. The demo proxy runs in tmux session `demo-proxy`.
- The walkthrough video shows:
  - Update of type 06 (REVERAL to REVERSAL) with the two-step F10 confirm.
  - Delete of 07, refused with "Please delete associated child records first: SQLCODE: -532". The PostgreSQL FK error is mapped to Db2 -532.
  - Add of 08 through CTTU: not found, then F5, description, Enter, F5.
  - F3 goes to COADM01C, which is the facade and correct: legacy `COTRTUPC.cbl` lines 366-371 initialise the COMMAREA on entry from the list, so F3 always goes to the admin menu.
  - The list filtered on 08.
- Two client bugs were found and fixed while recording; neither was a Java defect. The client first sent only unprotected fields, then ignored dynamic `DFHBMPRF`/`DFHBMFSE` attributes.

## Media (`media/carddemo-poc-run/`)
| File | What |
|---|---|
| `01-progress-after-phase1.png` | Progress page after phase 1 |
| `02-wiki-index-after-phase1.png` | Wiki index after phase 1 |
| `03-scopes-matrix-after-scope-approval.png` | Scopes matrix after the scope approvals |
| `04-progress-after-scope-approval.png` | Progress page after the scope approvals |
| `05-wiki-waves.png` | Wiki waves page |
| `06-progress-after-phase7.png` | Progress page at the end |
| `07-scopes-matrix-after-phase7.png` | Scopes matrix at the end (poc through 7-verify, parity badge) |
| `08-wiki-programs.png` | Wiki programs list |
| `09-migrated-app-ctli-after-add.png` | CTLI screen filtered on the new type 08 |
| `10-migrated-app-ctli-cttu-walkthrough.webm` | Video: migrated CTLI/CTTU walkthrough (about 37 s) |
| `11-java-build-and-tests.png` | `mvn test` without and with PostgreSQL: 153 tests, 0 failures |
| `12-legacy-golden-capture.png` | `bin/run-legacy.sh poc` output: 9 GOLDEN, 11 NOT MEASURED |
| `13-parity-report-phase7.png` | Parity report with the coverage caveat |
| `14-wiki-program-COBTUPDT.png` | Wiki page for COBTUPDT |

## Kit defects and friction (details in `kit-evaluation.md`, round 3)
- Gates can pass while the work is thin:
  - The phase 5 gate passes with 0 goldens.
  - The phase 6 gate runs `package -DskipTests`.
  - The phase 7 parity percentage excludes not-measured cases, so 1 of 5 programs measured reads as 100%.
  - The phase 7 gate doesn't pass `--config`, so approved normalisations would never apply.
- Approvals are not bound to content: phase 2 stayed approved after its files changed until I re-gated by hand.
- Scope tooling problems:
  - `scope.py` ignores dynamic-target candidate lists.
  - `SCOPE.md` isn't regenerated when boundary items are added.
  - The decision parser rejects "word: note".
  - `--modules` errors for folders without programs.
- Templates and prompts:
  - The shared phase 6 prompt has an unrendered `{{unit.programs}}`.
  - The shared `SCOPE.md` template says "phases 3 to 8".
- The approve guard is only an IDE hook; the runner itself lets an agent approve.
- The parity contract (`case.json` location, input format) is not specified, so harness and generator disagreed until phase 7.

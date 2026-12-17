# Data mapping: CardDemo, scope `shared` (foundation)

_Phase 4. Drafts in `modernization/data/` come from `tools/map_copybooks.py` (kit `f2208fe`). This document records the reviewed decisions for what the foundation scope owns (`modernization/scopes/shared/closure.json`): 20 copybooks and one data store, ACCTDATA._

## Stores in scope
| Legacy store | Type (Db2/VSAM KSDS/ESDS/IMS/seq) | Layout (copybook/DCLGEN/DBD) | PostgreSQL table | Primary key | Notes |
|---|---|---|---|---|---|
| AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS (CICS FILE `ACCTDAT`) | VSAM KSDS, key offset 0 length 11, record 300 bytes | CVACT01Y `ACCOUNT-RECORD` (`app/cpy/CVACT01Y.cpy:4`) | `account` | `acct_id` | Legacy stays system of record (poc `SCOPE.md`: `legacy-system-of-record`). The table is the target shape and the read model for migrated readers (COACCT01); no migrated writer in this POC |

Owned copybooks that are **not stores** become Java types only (no table): COCOM01Y (COMMAREA / session context), COTTL01Y (titles), CSDAT01Y (date work area), CSMSG01Y / CSMSG02Y (messages, abend record), CSSETATY (attribute-setting procedure copybook), CSSTRPFY (PF-key mapping procedure copybook), CSUTLDWY (date-edit work area), CVCRD01Y (card screen work fields), CSUSR01Y (user record, used by poc only as a COMMAREA-adjacent layout; the USRSEC store is not in any scope yet), CVACT02Y (card record, copied into COTRTLIC working storage but no card store is in any scope), DCLTRTYP (DCLGEN host variables for `transaction_type`, whose table is owned and mapped by `poc`).

Owned copybooks whose stores are in **no scope yet** are deliberately not mapped now, because mapping them without a consuming scope would be speculative: CVACT03Y (CARDXREF), CVCUS01Y (CUSTDATA), CVTRA05Y (TRANSACT), CIPAUDTY / CIPAUSMY (IMS PAUTDTL1 / PAUTSUM0), IMSFUNCS and PAUTBPCB (IMS call plumbing, not carried). They are mapped by this foundation scope when the first business scope that uses them is defined.

## Field decisions requiring review
| Table.column | Legacy field / PIC | Decision | Reason | Approved by |
|---|---|---|---|---|
| account.acct_id | ACCT-ID `9(11)` zoned | `BIGINT` + `CHECK (acct_id BETWEEN 0 AND 99999999999)` | Draft note "unsigned in source": negatives are impossible in an unsigned PIC; the check also bounds it to 11 digits | agent (delegated by repo owner, POC run) |
| account.acct_curr_bal, acct_credit_limit, acct_cash_credit_limit, acct_curr_cyc_credit, acct_curr_cyc_debit | `S9(10)V99` zoned, trailing overpunch sign | `NUMERIC(12,2)`; Java `BigDecimal` scale 2 | Exact money, never floating point | agent (delegated by repo owner, POC run) |
| account.acct_open_date, acct_expiration_date, acct_reissue_date | `X(10)` (`YYYY-MM-DD` in the seed data) | `CHAR(10)` text, not `DATE` | The legacy field is text and nothing validates it; converting would invent a rule. Revisit when a scope that writes accounts is migrated | agent (delegated by repo owner, POC run) |
| account.acct_expiration_date | ACCT-EXPIRAION-DATE (typo in source) | Column renamed to the correct spelling; legacy name kept in a column comment | Readability; the mapping JSON keeps the byte offset | agent (delegated by repo owner, POC run) |
| account.acct_active_status | `X(01)` | `CHAR(1)`, no CHECK | No 88-levels in CVACT01Y; seed data has `Y`/`N` but no rule restricts it | agent (delegated by repo owner, POC run) |
| account.acct_addr_zip, acct_group_id | `X(10)` | `CHAR(10)` (fixed, blank-padded) | Keeps legacy padding for byte parity of replies that echo them (COACCT01) | agent (delegated by repo owner, POC run) |
| (FILLER) | `X(178)` | Not carried | Unused filler; reconciliation hashes the 122 mapped bytes | agent (delegated by repo owner, POC run) |

## Conversion
- Code page: IBM-037 (CardDemo's Db2 and VSAM data are CCSID EBCDIC; the export ships ASCII copies in `app/data/ASCII/`) to UTF-8.
- Packed/zoned decimal handling and sign conventions: CVACT01Y amounts are zoned decimal with the sign overpunched in the last byte (`{` = +0, `A`-`I` = +1..9, `}` = -0, `J`-`R` = -1..9 in the ASCII copy, e.g. `00000001940{` = +194.00). Decode digit by digit to `BigDecimal` with scale 2; never via floating point.
- Dates (two-digit years; windowing rule if approved): none; account dates are 10-character text with four-digit years.
- Low-values/high-values and spaces in numeric fields: reject the record at load and report it; never default to zero.

## Unload / load / reconcile
| Table | Unload method | Load method | Count check | Sum check (columns) | Hash check |
|---|---|---|---|---|---|
| account | IDCAMS REPRO of the KSDS to a fixed 300-byte sequential file (as `app/jcl/ACCTFILE.jcl` does in reverse), transferred in binary | Java loader decoding CVACT01Y byte offsets (`cvact01y.mapping.json`) into `account` with `COPY` | Records in = rows out | Sum of each NUMERIC column (curr_bal, credit_limit, cash_credit_limit, curr_cyc_credit, curr_cyc_debit) | SHA-256 over records re-encoded to the 300-byte layout, sorted by key |

## Flyway migrations
| Version | File | Contents |
|---|---|---|
| 1 | `migrated/src/main/resources/db/migration/V1__shared_account.sql` | `account` table, PK and range check (applied to PostgreSQL 16.16 on this VM) |

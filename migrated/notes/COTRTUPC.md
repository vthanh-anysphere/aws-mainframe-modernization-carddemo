# COTRTUPC (transaction CTTU) - migration notes

Source: `app/app-transaction-type-db2/cbl/COTRTUPC.cbl`, map `COTRTUP`/`CTRTUPA`. Java: `poc.cotrtupc.CotrtupcProgram` (CICS facade program) and `poc.cotrtupc.CotrtupcDao` (JdbcTemplate on `transaction_type`). Tests: `CotrtupcProgramTest` (28 tests, embedded PostgreSQL).

## Decisions
- **One task per call.** Each `handle()` builds a new `Task` that holds the working storage for one CICS task. Paragraphs are methods with the same names, called in the legacy order. `GO TO` becomes `return`.
- **Fixed-width fields.** Strings keep COBOL widths and are space padded. LOW-VALUES is `'\0'`. `TRIM` removes spaces only, and a field that is all spaces trims to "". `UPPER-CASE` changes a-z only. Comparisons pad the shorter operand with spaces.
- **programState.** It holds WS-THIS-PROGCOMMAREA under its COBOL names: `TTUP-CHANGE-ACTION` (one character, `"\0"` = LOW-VALUES), `TTUP-OLD-TTYP-TYPE`, `TTUP-OLD-TTYP-TYPE-DESC`, `TTUP-NEW-TTYP-TYPE` and `TTUP-NEW-TTYP-TYPE-DESC`. A key missing from the request is read as LOW-VALUES.
- **Received fields** (`TRTYPCD`, `TRTYDSC`). A field that is absent arrives as LOW-VALUES (not transmitted). Any other value is padded with spaces to the field length (BMS default justification). The RECEIVE response code is not checked, as in the legacy program.
- **Sent fields.** Every named map field is returned. Where the symbolic output starts with X'00', BMS sends the map's INITIAL instead (or nothing), so `value` is that INITIAL or "". A LOW-VALUES attribute or colour byte means the map's ATTRB/COLOR applies. The DFHBMSCA constants are written as BMS words:

  | Constant | Words |
  |---|---|
  | DFHBMPRF | PROT, NORM, FSET |
  | DFHBMFSE | UNPROT, NORM, FSET |
  | DFHBMDAR | UNPROT, DRK (X'4C' is unprotected dark) |
  | DFHBMASB | ASKIP, BRT |

  `cursor=true` marks the field that got `MOVE -1 TO ...L`. IC and HILIGHT=UNDERLINE are not attribute words and are left out.
- **Header.** The date (MM/DD/YY) and time (HH:MM:SS) come from an injectable `java.time.Clock`. Spring uses a `Clock` bean if one exists, otherwise the system clock. Titles come from COTTL01Y.
- **Endings.** F3 returns `ending=XCTL` with `xctlProgram` (trailing spaces removed) and CARDDEMO-COMMAREA only, because XCTL passes no program extension. `EXEC CICS ABEND` returns `ending=ABEND`, `abendCode=9999`, `commarea=null`, and `text` = ABEND-DATA (134 bytes: code, culprit, reason, message). Any other Java runtime exception is handled like HANDLE ABEND: ABEND-ROUTINE with ABEND-MSG still spaces.
- **Database.** Each statement runs in its own transaction (autocommit). SYNCPOINT after a successful change is therefore already done. Failed statements are undone on their own, which matches Db2 statement atomicity followed by the implicit commit at task end. SQLCODE values come from `Db2SqlCodes`; zero rows gives +100. No schema prefix (CARDDEMO) is used.
- **SQLERRM in messages** (BR-COTRTUPC-040). STRING copies the whole SQLERRM group, so the message holds two raw bytes for SQLERRML (binary length, high byte then low byte) followed by SQLERRMC padded to 70. Java writes these as chars `\u0000` and `(char) len`. For example, `boom on update` becomes `"\u0000\u000e"` followed by the text.

## Suspected defects reproduced (not fixed)
| Rule | Behaviour kept |
|---|---|
| BR-COTRTUPC-001, -004 | A fresh start clears the whole commarea (user id, caller), so F3 always goes to COADM01C/CA00 and the user type is forced to 'A'. |
| BR-COTRTUPC-009 | 'No input received' never appears; 'Tran Type code must be supplied.' is always set first. |
| BR-COTRTUPC-010, -012 | TEST-NUMVAL accepts sign and decimal ('-1', '+1', '1.', '.5'). Conversion to PIC 9(02) drops the sign and the fraction: '-1' becomes 01, and '.5' becomes 00, which is then looked up. |
| BR-COTRTUPC-013 | The state is set to 'K' and immediately back to 'not fetched'. The typed bad code is not redisplayed: 3201 blanks it, so only the red attribute shows. |
| BR-COTRTUPC-018 (see catalog finding below) | On the not-found screen, any non-blank code is treated as "the same key" and looked up again **without** the 2-digit conversion. Typing `2` searches `'2 '`, and F5 then inserts type `'2 '`. |
| BR-COTRTUPC-020 | Change detection ignores case, so a case-only edit gives 'No change detected...'. |
| BR-COTRTUPC-026 | The re-read branch for F12 is dead (validation flags are spaces after INITIALIZE). Cancelling an update shows the original values in state 'B'; Enter then moves to 'E' with 'No change detected'. |
| BR-COTRTUPC-028 | The description is bound with length 50 and stored padded to 50 characters. |
| BR-COTRTUPC-029 | Save is update-else-insert, so a row deleted by someone else is re-created. |
| BR-COTRTUPC-030 | Only -911 is a lock error. A positive warning code other than +100 would count as success. |
| BR-COTRTUPC-031 | The 'Update of record failed' marker is overwritten by the detailed STRING, so the state becomes 'C' and the info line says 'Changes committed to database'. The insert error message shows the UPDATE's code (`  100`). No rollback is issued. |
| BR-COTRTUPC-032 | Last writer wins; 'Record changed by some one else' is never produced. |
| BR-COTRTUPC-035 | On -532 the state stays '8' (start delete), and SQLERRM is written twice (the message is truncated after the first copy). The next Enter or F5 abends; F12 gives 'Invalid key pressed'; F3 exits. |
| BR-COTRTUPC-036 | A delete that finds no row (+100) is reported as 'Delete failed with message:SQLCODE :  100:' with an empty SQLERRM. |
| BR-COTRTUPC-038 | ABEND-CODE '0001' is overwritten by '9999'. System abends show a blank message (ABEND-MSG starts as spaces, not LOW-VALUES). |
| BR-COTRTUPC-039 | WS-NO-INFO-MESSAGE is never true at 3390, so the info line is always ASKIP,BRT. Centring uses (40 - len) / 2 + 1, truncated. |
| BR-COTRTUPC-006 | The F6=Add hint is never shown. On the delete confirmation, FKEYS is set to DFHBMDAR, which also unprotects it. |

## Not reproduced exactly
- **SQLERRMC text.** Db2 puts message tokens in SQLERRMC; PostgreSQL gives a message text. Java uses the first line of the driver message without `ERROR: `, cut to 70 characters. SQLCODEs that the program does not test print as -999 (see `Db2SqlCodes`), so messages for those codes differ from Db2.
- **SQLERRML bytes.** These are the raw byte values of a big-endian halfword shown as Java chars. On the mainframe the same bytes would be displayed through EBCDIC.
- **SQLCA after success or +100.** Modelled as SQLERRML 0 with spaces. Db2 may leave different content; it only shows in the +100 delete-failure message.
- **Empty VARCHAR description.** `DCL-TR-DESCRIPTION-TEXT(1:0)` is invalid in COBOL; Java treats it as spaces.
- **Dropped side effects.** Moves to CCARD-ERROR-MSG, CCARD-NEXT-* and WS-COMMAREA have no observable effect and are not modelled.
- **Untested SQLCODEs.** Positive warning SQLCODEs other than +100 cannot be produced by the DAO.

## Assumptions
- If a commarea arrives without programState (for example XCTL from another program with context 1), the program extension is LOW-VALUES. In CICS those bytes lie beyond EIBCALEN and are undefined.
- An AID not handled by CSSTRPFY (PA3) leaves CCARD-AID as spaces, which is an invalid key.
- A request field sent as "" is treated as a modified field cleared to spaces.

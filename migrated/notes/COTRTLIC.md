# COTRTLIC (transaction CTLI) - migration notes

Source: `app/app-transaction-type-db2/cbl/COTRTLIC.cbl`, map `COTRTLI`/`CTRTLIA`. Java: `poc.cotrtlic.CotrtlicProgram` (CICS facade program), `poc.cotrtlic.CotrtlicState` (WS-THIS-PROGCOMMAREA) and `poc.cotrtlic.CotrtlicDao` (JdbcTemplate on `transaction_type`). Tests: `CotrtlicProgramTest` (38 tests, embedded PostgreSQL).

## Decisions
- **One task per call.** Each `handle()` builds a new `Interaction` holding the working storage of one CICS task. The paragraphs are methods, named in their comments and called in the legacy order. `GO TO COMMON-RETURN` becomes `return commonReturn()`.
- **Working storage semantics.** Strings keep their COBOL widths. LOW-VALUES is `'\0'`. `INITIALIZE WS-MISC-STORAGE` runs at the start of every task, so flags start as **spaces**, not as their LOW-VALUES 88 values. Several defects below come from this. `TRIM` removes spaces only (all spaces trims to ""). `UPPER-CASE` changes a-z only.
- **programState** = WS-THIS-PROGCOMMAREA: `typeCd`, `typeDesc`, `rowCodes`/`rowDescs` (7 each), `rowSelected`, `firstTrCode`, `lastTrCode`, `screenNum` (0-9), `lastPageDisplayed` (0 = shown, 9 = not shown), `nextPageInd`, `deleteFlag`, `updateFlag`. Single-character flags are one-character strings, and `"\u0000"` means LOW-VALUES. Missing keys take their INITIALIZE value (spaces or 0).
- **Received fields** (`TRTYPE`, `TRDESC`, `TRTSELn`, `TRTTYPn`, `TRTYPDn`). An absent or empty field becomes LOW-VALUES (not transmitted). Any other value is padded with spaces to the BMS length.
- **Sent fields.** Every named map field is returned. `value` is the symbolic output with X'00' removed, so a field left at LOW-VALUES is "". When the program sets no attribute, the map's ATTRB words apply. DFHBMPRO becomes PROT, NORM; DFHBMPRF becomes PROT, NORM, FSET; DFHBMFSE becomes UNPROT, NORM, FSET; DFHBMASF becomes ASKIP, NORM, FSET. IC is left out. `cursor=true` is set on **every** field that got `MOVE -1 TO ...L`; BMS puts the cursor on the first one in map order.
- **Header.** The date (MM/DD/YY) and time (HH:MM:SS) come from a `java.time.Clock`. The Spring constructor takes a unique `Clock` bean if one exists, otherwise the system clock. Tests pass a fixed clock.
- **Endings.** F3 returns `ending=XCTL` with `xctlProgram` = CDEMO-TO-PROGRAM (trimmed; COADM01C in practice). F2 returns XCTL to COTRTUPC. Both carry CARDDEMO-COMMAREA only, with an empty programState. A failed priming query returns `ending=END` with `text` = the 800-byte WS-LONG-MSG (SEND TEXT, then RETURN without TRANSID).
- **Cursors.** C-TR-TYPE-FORWARD is one SELECT with the same predicates and `ORDER BY tr_type COLLATE "C"`, `LIMIT 8` (7 rows plus the look-ahead). C-TR-TYPE-BACKWARD uses `<`, DESC and `LIMIT 7`. The FETCH loops run over the returned list, so +100 happens exactly where Db2 would return it. The flag tests `(:flag = '1' AND ...) OR :flag <> '1'` are kept as SQL.
- **LIKE.** `tr_description LIKE TRIM(?) ESCAPE ''`. PostgreSQL's default escape is backslash and Db2 has none, so `ESCAPE ''` keeps `%`, `_` and `\` exactly as typed. The match is case-sensitive, as in Db2.
- **Host variables containing LOW-VALUES** (an untouched start key, or a code from an empty row) are bound with the NUL characters removed. X'00' sorts first, so `>=` still returns all rows and `<` returns none.
- **Database units of work.** Each statement autocommits. A successful UPDATE or DELETE is followed by SYNCPOINT in the legacy code. A failed one changed nothing, and the legacy program issues no rollback.

## Suspected defects reproduced (not fixed)
| Rule | Behaviour kept |
|---|---|
| BR-COTRTLIC-011 | 1210-EDIT-ARRAY tests the filter-changed flags before 1220/1230 set them (they are spaces), so row actions typed with a new filter are **not** discarded. The delete or update becomes pending without any prompt, because the prompt needs "filters unchanged", and F10 then executes it (test `br011_filterChangeOrdering`). |
| BR-COTRTLIC-018 | Page number PIC 9(1): F8 from page 9 gives 0, the read sets it back to 1, and the next F7 says 'No previous pages to display' and re-reads the same page. SUBTRACT from 0 gives 1 (the sign is lost). |
| BR-COTRTLIC-016 | Fewer than 7 earlier rows: +100 is reported as 'Error on fetch Cursor C-TR-TYPE-BACKWARD SQLCODE:  100 ...', the top rows stay empty and the first code is not updated. Also, F7 that **lands** on page 1 always shows 'No previous pages to display', because 2500 sees PF7 with CA-FIRST-PAGE after the decrement. That message also hides the backward-fetch error. |
| BR-COTRTLIC-023 | F10 compares only the row number. Changing U to D (or D to U) on the same row runs the other action at once. Also, CA-DELETE-FLAG / CA-UPDATE-FLAG stay 'Y' until a success or a reset, so F10 stays a "valid" key long after the action letter is gone (it then falls to WHEN OTHER). |
| BR-COTRTLIC-025 | After a successful delete the page is not re-read: the deleted row is still shown. Then CARDDEMO-COMMAREA is INITIALIZEd, so the user type (and user id) become spaces. |
| BR-COTRTLIC-026 | +100 on DELETE gives 'Delete failed with message: SQLCODE:  100'. |
| BR-COTRTLIC-029 | A case-only change gives 'No change detected...' but F10 saves the new casing. The message remains next to 'HIGHLIGHTED row was updated'. |
| BR-COTRTLIC-030 | DCL-TR-DESCRIPTION-LEN = LENGTH of the 50-byte input row, so the description is stored padded to 50. |
| BR-COTRTLIC-031 | A positive SQLCODE other than +100 on UPDATE matches no branch. -911 is also an input error, so the cursor is not placed on the type filter. |
| BR-COTRTLIC-012 | A failed COUNT leaves the count at 0, so its error text is overwritten by 'No Records found for these filter conditions'. |
| BR-COTRTLIC-013 | An invalid or empty-result filter redisplays the old rows, protected. |
| BR-COTRTLIC-032 | WS-LONG-MSG is cut to 75 characters in WS-RETURN-MSG (ERRMSG shows 75 + 3 spaces). |
| BR-COTRTLIC-033 | Labels are kept verbatim ('C-TR-TYPE-FORWARD Open', the backward labels). |
| BR-COTRTLIC-035 | 2100 moves DFHBMDAR (an attribute constant) into the colour byte INFOMSGC. This is not a colour; see "Not reproduced exactly". |
| BR-COTRTLIC-037 | Filters become ASKIP/blue whenever any row had an action code on input, even on F7/F8, where the selections are then cleared. |
| (no rule) | 2500's `WHEN WS-NO-INFO-MESSAGE` is always true (2100 has just cleared the info line), so the update-success info set by 9200 and the `WHEN OTHER` branch are dead. The delete/update prompt shows whenever no filter changed. |

## Not reproduced exactly
- **DSNTIAC text.** The 720-byte formatted text is replaced by the PostgreSQL exception message (spaces when there is no exception, such as +100). Only the 75-character prefix is visible, so the first ~14 to 30 characters after `SQLCODE:nnnnn ` differ from Db2. SQLCODEs other than those in `Db2SqlCodes` show as -999. Note: INITIALIZE WS-MISC-STORAGE also zeroes WS-DSNTIAC-MESG-LEN (VALUE +720 is not reapplied), so on Db2 the DSNTIAC call may itself fail and produce 'DSNTIAC CDnn'. This could not be verified without a Db2/CICS run.
- **FETCH and CLOSE failures of C-TR-TYPE-FORWARD** cannot be triggered, because all rows are read at OPEN. The labels 'C-TR-TYPE-FORWARD fetch' and 'C-TR-TYPE-FORWARD close' are therefore unreachable. A failed backward OPEN is followed by FETCH and CLOSE with SQLCODE -501 (cursor not open), as Db2 would do. The OPEN message wins because it is first.
- **INFOMSGC = DFHBMDAR** is reported as the map colour (NEUTRAL). The 3270 result of an invalid colour value is not modelled. It only applies while the info line is blank.
- **CC-WORK-AREA fields** (CCARD-ERROR-MSG, CCARD-NEXT-PROG/MAPSET/MAP) are written but never sent or saved, so they are not modelled. WS-TYPE-CD-DELETE-FILTER is unused.

## Assumptions
- A request without programState on re-entry is read as INITIALIZE values. On Db2 this is unreachable: the bytes after CARDDEMO-COMMAREA are undefined when the caller passed only CARDDEMO-COMMAREA, and the program INITIALIZEs them anyway when entered from another program.
- INITIALIZE of the FILLER group in WS-THIS-PROGCOMMAREA still sets the named WS-CA-ALL-ROWS-OUT to spaces (not LOW-VALUES). After a reset, rows are therefore "non-empty" until the next read.
- `FUNCTION TRIM` of an all-space field has length 0. The program's own checks (`LENGTH(TRIM(..)) = 0`) assume this.
- A field received empty is LOW-VALUES (BMS sets nulls when the length is 0).
- The `WHEN CCARD-AID-PFK03` branch of the main EVALUATE is unreachable (F3 transfers earlier). It shares its code with the REENTER branch, which is implemented.

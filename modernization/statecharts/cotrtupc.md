# Statechart: CTTU transaction type maintenance (COTRTUPC)

The screen state COTRTUPC keeps between key presses in TTUP-CHANGE-ACTION PIC X(1) (COTRTUPC.cbl:296-327),
returned with EXEC CICS RETURN TRANSID('CTTU') in the COMMAREA. One key press is one use-case call
(`TypeUpdateTransaction.handle`); the stored state is `TypeUpdateCommarea.state()`.

The diagram below is generated from the code: `TypeUpdateMachine.mermaid()`
(migrated/src/main/java/com/carddemo/modernization/transactiontypeupdate/domain/TypeUpdateMachine.java). The use case
replays the legacy paragraphs and does not read the table; the stateful property test checks every stored state change
the use case makes against it.

Legacy evidence (every SET of a TTUP-CHANGE-ACTION 88-level):

| Line(s) | Statement | Event in the diagram |
|---|---|---|
| COTRTUPC.cbl:374 | no COMMAREA: SET TTUP-DETAILS-NOT-FETCHED | START |
| COTRTUPC.cbl:405-419 | 'simulate initial entry' EVALUATE: SET CDEMO-PGM-ENTER, TTUP-DETAILS-NOT-FETCHED (line 418) | RESET |
| COTRTUPC.cbl:465-478 | fresh start (from COADM01C / COTRTLIC, or PGM-ENTER and not fetched): SET TTUP-DETAILS-NOT-FETCHED (line 477) | START, RESET |
| COTRTUPC.cbl:479-488 | F4 in 9: SET TTUP-START-DELETE (line 484), PERFORM 9800-DELETE-PROCESSING | DELETED, DELETE_REFUSED, DELETE_FAILED |
| COTRTUPC.cbl:493-498 | F4 in S: SET TTUP-CONFIRM-DELETE (line 495) | ASK_DELETE |
| COTRTUPC.cbl:503-508 | F5 in X: SET TTUP-CREATE-NEW-RECORD (line 505) | ADD |
| COTRTUPC.cbl:700-731 | 1200-EDIT-MAP-INPUTS: not-found re-entry (704), code not supplied (724), code invalid (729 K then 730) | LOOKUP_*, CODE_REJECTED |
| COTRTUPC.cbl:753, 775 | description edits: SET TTUP-CHANGES-NOT-OK / TTUP-CHANGES-OK-NOT-CONFIRMED | EDIT_REJECTED, EDIT_ACCEPTED |
| COTRTUPC.cbl:985-1007 | 2000-DECIDE-ACTION, not fetched or F12: found (994), not found (996), delete cancelled (1002), update cancelled (1005), otherwise (1007) | LOOKUP_FOUND, LOOKUP_NOT_FOUND, CANCEL_DELETE, CANCEL_UPDATE |
| COTRTUPC.cbl:1018-1042 | 2000-DECIDE-ACTION: confirm delete kept (1018), changes validated (1029), cancelled change re-edited (1042) | EDIT_ACCEPTED, NO_CHANGE |
| COTRTUPC.cbl:1053-1055, 1065-1072 | F5 on not-found and 'saved' branches of 2000: never reached (BR-COTRTUPC-039) | not drawn |
| COTRTUPC.cbl:1073-1080 | WHEN OTHER: ABEND-CODE '0001', 'UNEXPECTED DATA SCENARIO', PERFORM ABEND-ROUTINE | ABEND |
| COTRTUPC.cbl:1580-1589 | 9600-WRITE-PROCESSING: lock error (1582), failed (1584, never reached, BR-COTRTUPC-026), changed by someone else (1586, never reached, BR-COTRTUPC-023), done (1588) | SAVED, SAVE_LOCKED |
| COTRTUPC.cbl:1636, 1652 | 9800-DELETE-PROCESSING: SET TTUP-DELETE-DONE / TTUP-DELETE-FAILED; -532 leaves TTUP-START-DELETE | DELETED, DELETE_FAILED, DELETE_REFUSED |
| COTRTUPC.cbl:577-608 | 0001-CHECK-PFKEYS: a rejected key keeps the state and sets 'Invalid key pressed' | INVALID_KEY |
| COTRTUPC.cbl:429-460 | F3: SYNCPOINT and XCTL to the caller or COADM01C, from every state | note (EXIT) |

States: NOT_FETCHED = LOW-VALUES or SPACES, DETAILS_NOT_FOUND = 'X', SHOW_DETAILS = 'S', CREATE_NEW_RECORD = 'R',
CHANGES_NOT_OK = 'E', CHANGES_OK_NOT_CONFIRMED = 'N', CHANGES_OKAYED_AND_DONE = 'C', CHANGES_OKAYED_LOCK_ERROR = 'L',
CHANGES_OKAYED_BUT_FAILED = 'F', CHANGES_BACKED_OUT = 'B', CONFIRM_DELETE = '9', START_DELETE = '8', DELETE_DONE = '7',
DELETE_FAILED = '6'. Never stored at the end of a key press: INVALID_SEARCH_KEYS 'K' (overwritten at line 730),
REVIEW_NEW_RECORD 'V' (never set) and CHANGES_OKAYED_BUT_FAILED 'F' (BR-COTRTUPC-026); F still has its RESET
transition because COTRTUPC.cbl:411 tests it (TTUP-CHANGES-FAILED).

```mermaid
stateDiagram-v2
    [*] --> NOT_FETCHED : START
    NOT_FETCHED --> NOT_FETCHED : CODE_REJECTED
    NOT_FETCHED --> SHOW_DETAILS : LOOKUP_FOUND
    NOT_FETCHED --> DETAILS_NOT_FOUND : LOOKUP_NOT_FOUND
    DETAILS_NOT_FOUND --> CREATE_NEW_RECORD : ADD
    DETAILS_NOT_FOUND --> SHOW_DETAILS : LOOKUP_FOUND
    DETAILS_NOT_FOUND --> DETAILS_NOT_FOUND : LOOKUP_NOT_FOUND
    DETAILS_NOT_FOUND --> NOT_FETCHED : CODE_REJECTED
    DETAILS_NOT_FOUND --> NOT_FETCHED : RESET
    SHOW_DETAILS --> CONFIRM_DELETE : ASK_DELETE
    SHOW_DETAILS --> SHOW_DETAILS : NO_CHANGE
    SHOW_DETAILS --> CHANGES_NOT_OK : EDIT_REJECTED
    SHOW_DETAILS --> CHANGES_OK_NOT_CONFIRMED : EDIT_ACCEPTED
    SHOW_DETAILS --> NOT_FETCHED : CODE_REJECTED
    SHOW_DETAILS --> NOT_FETCHED : RESET
    CREATE_NEW_RECORD --> CHANGES_NOT_OK : EDIT_REJECTED
    CREATE_NEW_RECORD --> CHANGES_OK_NOT_CONFIRMED : EDIT_ACCEPTED
    CREATE_NEW_RECORD --> NOT_FETCHED : RESET
    CHANGES_NOT_OK --> CHANGES_NOT_OK : NO_CHANGE
    CHANGES_NOT_OK --> CHANGES_NOT_OK : EDIT_REJECTED
    CHANGES_NOT_OK --> CHANGES_OK_NOT_CONFIRMED : EDIT_ACCEPTED
    CHANGES_NOT_OK --> NOT_FETCHED : CODE_REJECTED
    CHANGES_OK_NOT_CONFIRMED --> CHANGES_OK_NOT_CONFIRMED : EDIT_ACCEPTED
    CHANGES_OK_NOT_CONFIRMED --> CHANGES_OKAYED_AND_DONE : SAVED
    CHANGES_OK_NOT_CONFIRMED --> CHANGES_OKAYED_LOCK_ERROR : SAVE_LOCKED
    CHANGES_OK_NOT_CONFIRMED --> CHANGES_BACKED_OUT : CANCEL_UPDATE
    CHANGES_BACKED_OUT --> CHANGES_NOT_OK : NO_CHANGE
    CHANGES_BACKED_OUT --> CHANGES_NOT_OK : EDIT_REJECTED
    CHANGES_BACKED_OUT --> CHANGES_OK_NOT_CONFIRMED : EDIT_ACCEPTED
    CHANGES_BACKED_OUT --> NOT_FETCHED : CODE_REJECTED
    CHANGES_BACKED_OUT --> NOT_FETCHED : RESET
    CONFIRM_DELETE --> DELETE_DONE : DELETED
    CONFIRM_DELETE --> START_DELETE : DELETE_REFUSED
    CONFIRM_DELETE --> DELETE_FAILED : DELETE_FAILED
    CONFIRM_DELETE --> NOT_FETCHED : CANCEL_DELETE
    CONFIRM_DELETE --> NOT_FETCHED : CODE_REJECTED
    CONFIRM_DELETE --> CHANGES_NOT_OK : EDIT_REJECTED
    CONFIRM_DELETE --> CHANGES_OK_NOT_CONFIRMED : EDIT_ACCEPTED
    START_DELETE --> NOT_FETCHED : CODE_REJECTED
    START_DELETE --> CHANGES_NOT_OK : EDIT_REJECTED
    START_DELETE --> CHANGES_OK_NOT_CONFIRMED : EDIT_ACCEPTED
    CHANGES_OKAYED_AND_DONE --> NOT_FETCHED : RESET
    CHANGES_OKAYED_LOCK_ERROR --> NOT_FETCHED : RESET
    CHANGES_OKAYED_BUT_FAILED --> NOT_FETCHED : RESET
    DELETE_DONE --> NOT_FETCHED : RESET
    DELETE_FAILED --> NOT_FETCHED : RESET
    NOT_FETCHED --> NOT_FETCHED : INVALID_KEY
    DETAILS_NOT_FOUND --> DETAILS_NOT_FOUND : INVALID_KEY
    SHOW_DETAILS --> SHOW_DETAILS : INVALID_KEY
    CREATE_NEW_RECORD --> CREATE_NEW_RECORD : INVALID_KEY
    CONFIRM_DELETE --> CONFIRM_DELETE : INVALID_KEY
    START_DELETE --> START_DELETE : INVALID_KEY
    CHANGES_NOT_OK --> CHANGES_NOT_OK : INVALID_KEY
    CHANGES_OK_NOT_CONFIRMED --> CHANGES_OK_NOT_CONFIRMED : INVALID_KEY
    CHANGES_BACKED_OUT --> CHANGES_BACKED_OUT : INVALID_KEY
    NOT_FETCHED --> [*] : ABEND
    DETAILS_NOT_FOUND --> [*] : ABEND
    CONFIRM_DELETE --> [*] : ABEND
    START_DELETE --> [*] : ABEND
    CHANGES_OK_NOT_CONFIRMED --> [*] : ABEND
    note right of NOT_FETCHED : EXIT (F3) leaves from every state
```

Transitions that need field contents a 3270 cannot send (typing into a protected field) are declared because the
program accepts any contents RECEIVE MAP returns (BR-COTRTUPC-036): CODE_REJECTED, EDIT_REJECTED and EDIT_ACCEPTED
out of SHOW_DETAILS (code changed), CONFIRM_DELETE and START_DELETE. ABEND out of NOT_FETCHED and DETAILS_NOT_FOUND
is a SELECT failure without an SQLCODE (OQ-6-1), out of CHANGES_OK_NOT_CONFIRMED an UPDATE failure without one, out
of CONFIRM_DELETE a DELETE failure without one or F5 (BR-COTRTUPC-034), out of START_DELETE Enter or F5
(BR-COTRTUPC-034).

## Invariants

| Invariant | Test |
|---|---|
| Every stored state change of a key press is a declared transition; K, V and F are never stored; the returned COMMAREA always has the re-entry flag; an abend leaves only from a state the diagram marks | `TypeUpdateStatefulPropertyTest.onlyDeclaredTransitions` (jqwik, random conversations, with coverage checks that S, X, R, E, N, C, L, B, 9, 8, 7, 6 and ABEND are reached) |
| The table changes only on F5 in N (save) or F4 in 9 (delete) | `TypeUpdateStatefulPropertyTest.tableChangesOnlyOnSaveOrDelete` |
| Every description the program writes is exactly 50 characters (BR-COTRTUPC-024) | `TypeUpdateStatefulPropertyTest.savedDescriptionsAreFiftyLong` |
| F3 (or F15) always transfers, recording COTRTUPC/CTTU as the caller, user type A and the first-entry flag; no other key transfers | `TypeUpdateStatefulPropertyTest.exitAlwaysTransfers` |
| A key not accepted in the state keeps the state and shows 'Invalid key pressed', unless the state resets (C, L, F, 7, 6, B without an original record) | `TypeUpdateStatefulPropertyTest.rejectedKeyKeepsState` |
| Every screen keeps the widths of map CTRTUPA | `TypeUpdateStatefulPropertyTest.screensKeepWidths` |
| Every transition of the table appears in the diagram; the reachable states are all 88-levels but K, V and F | `TypeUpdateMachineTest.statechartStates` |
| The keys accepted in each state (BR-COTRTUPC-005) | `TypeUpdateMachineTest.acceptedKeys` |

Paths: migrated/src/test/java/com/carddemo/modernization/transactiontypeupdate/application/TypeUpdateStatefulPropertyTest.java,
migrated/src/test/java/com/carddemo/modernization/transactiontypeupdate/domain/TypeUpdateMachineTest.java.

## TLA+ model

Not written: one key press runs in one CICS task with one unit of work and no retry or restart. The concurrency the
flow has (another user changing the row between lookup and F5) is not checked by the legacy program at all
(BR-COTRTUPC-023) and is reproduced, not modelled.

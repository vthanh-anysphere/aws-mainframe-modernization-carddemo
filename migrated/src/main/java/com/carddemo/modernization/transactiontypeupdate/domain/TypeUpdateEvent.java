package com.carddemo.modernization.transactiontypeupdate.domain;

/** What a key press did to the stored screen state, named for the statechart. */
public enum TypeUpdateEvent {
    /** No COMMAREA, or arrival from the admin menu or the list: the blank search screen (BR-COTRTUPC-002). */
    START,
    /** A rejected key: the screen is shown again for the same state (BR-COTRTUPC-005). */
    INVALID_KEY,
    /** A finished or cancelled action returns to the search screen on the next key (BR-COTRTUPC-008). */
    RESET,
    /** Enter with a code that fails the code edits (BR-COTRTUPC-009). */
    CODE_REJECTED,
    /** The lookup found the row (BR-COTRTUPC-011). */
    LOOKUP_FOUND,
    /** The lookup found nothing or failed with an SQL error (BR-COTRTUPC-014, BR-COTRTUPC-015). */
    LOOKUP_NOT_FOUND,
    /** F5 on the not-found screen (BR-COTRTUPC-017). */
    ADD,
    /** Enter with values equal to the original record (BR-COTRTUPC-020). */
    NO_CHANGE,
    /** Enter with a change the description edits reject (BR-COTRTUPC-019). */
    EDIT_REJECTED,
    /** Enter with a change that passes the edits, or Enter again on validated changes (BR-COTRTUPC-021). */
    EDIT_ACCEPTED,
    /** F5 on validated changes: update or insert, success or reported as success (BR-COTRTUPC-022, BR-COTRTUPC-026). */
    SAVED,
    /** F5 on validated changes and the update hit SQLCODE -911 (BR-COTRTUPC-025). */
    SAVE_LOCKED,
    /** F12 on validated changes (BR-COTRTUPC-028). */
    CANCEL_UPDATE,
    /** F4 on the details screen (BR-COTRTUPC-030). */
    ASK_DELETE,
    /** F12 on the delete confirmation (BR-COTRTUPC-030). */
    CANCEL_DELETE,
    /** F4 on the delete confirmation, row deleted (BR-COTRTUPC-031). */
    DELETED,
    /** F4 on the delete confirmation, SQLCODE -532 (BR-COTRTUPC-032). */
    DELETE_REFUSED,
    /** F4 on the delete confirmation, any other result (BR-COTRTUPC-033). */
    DELETE_FAILED,
    /** F3: transfer to the caller (BR-COTRTUPC-007). */
    EXIT,
    /** The transaction ends abnormally (BR-COTRTUPC-034, BR-COTRTUPC-035). */
    ABEND
}

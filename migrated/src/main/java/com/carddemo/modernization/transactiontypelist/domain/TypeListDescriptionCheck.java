package com.carddemo.modernization.transactiontypelist.domain;

/**
 * WS-ARRAY-DESCRIPTION-FLGS and WS-EDIT-ALPHANUM-ONLY-FLAGS (COTRTLIC.cbl:133-137, 149-152). {@link #VALID} stands
 * for both LOW-VALUES and SPACES (88 FLG-ROW-DESCRIPTION-ISVALID), which is also the value after INITIALIZE.
 */
public enum TypeListDescriptionCheck {
    VALID, NOT_OK, BLANK
}

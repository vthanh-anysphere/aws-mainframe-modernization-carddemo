package com.carddemo.modernization.transactiontypelist.domain;

/**
 * WS-EDIT-TYPE-FLAG / WS-EDIT-DESC-FLAG (COTRTLIC.cbl:103-110). The byte is also a host variable of both list
 * cursors and the filter count ({@code :WS-EDIT-TYPE-FLAG = '1'}, lines 344-350, 1807-1817).
 */
public enum TypeListFilterState {
    BLANK(" "), NOT_OK("0"), VALID("1");

    private final String hostValue;

    TypeListFilterState(String hostValue) {
        this.hostValue = hostValue;
    }

    public String hostValue() {
        return hostValue;
    }
}

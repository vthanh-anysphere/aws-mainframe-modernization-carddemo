package com.carddemo.modernization.transactiontypelist.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * The filter host variables of C-TR-TYPE-FORWARD, C-TR-TYPE-BACKWARD and the 9100 count (COTRTLIC.cbl:338-368,
 * 1801-1818), as they stand when the statement runs. A flag other than '1' imposes no restriction.
 *
 * @param typeFlag :WS-EDIT-TYPE-FLAG
 * @param typeCdFilter :WS-TYPE-CD-FILTER PIC X(2)
 * @param descFlag :WS-EDIT-DESC-FLAG
 * @param descFilter :WS-TYPE-DESC-FILTER PIC X(52), the '%text%' pattern the SQL trims before LIKE
 */
@BusinessRule({"BR-COTRTLIC-006", "BR-COTRTLIC-007"})
public record TypeListCriteria(TypeListFilterState typeFlag, String typeCdFilter, TypeListFilterState descFlag, String descFilter) {

    public static final int DESC_FILTER_LENGTH = 52;
}

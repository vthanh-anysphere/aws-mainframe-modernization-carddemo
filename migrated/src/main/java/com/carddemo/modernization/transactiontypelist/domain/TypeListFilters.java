package com.carddemo.modernization.transactiontypelist.domain;

/**
 * The filter half of the screen edits (1220-EDIT-TYPECD, 1230-EDIT-DESC; COTRTLIC.cbl:1096-1178).
 *
 * @param inTypeCd WS-IN-TYPE-CD PIC X(2), the type filter as received
 * @param inTypeDesc WS-IN-TYPE-DESC PIC X(50), the description filter as received
 * @param typeFlag WS-EDIT-TYPE-FLAG
 * @param descFlag WS-EDIT-DESC-FLAG
 * @param typeChanged WS-TYPEFILTER-CHANGED: LOW-VALUES no, 'Y' yes, a space before 1220 has run
 * @param descChanged WS-DESCFILTER-CHANGED, same values
 * @param typeCdFilter WS-TYPE-CD-FILTER PIC X(2)
 * @param descFilter WS-TYPE-DESC-FILTER PIC X(52)
 */
public record TypeListFilters(
        String inTypeCd,
        String inTypeDesc,
        TypeListFilterState typeFlag,
        TypeListFilterState descFlag,
        TypeListFlag typeChanged,
        TypeListFlag descChanged,
        String typeCdFilter,
        String descFilter) {

    /** After INITIALIZE WS-MISC-STORAGE. */
    public static TypeListFilters initial() {
        return new TypeListFilters("  ", " ".repeat(TypeListRow.DESCRIPTION_LENGTH), TypeListFilterState.BLANK, TypeListFilterState.BLANK,
                TypeListFlag.SPACES, TypeListFlag.SPACES, "  ", " ".repeat(TypeListCriteria.DESC_FILTER_LENGTH));
    }

    public TypeListCriteria criteria() {
        return new TypeListCriteria(typeFlag, typeCdFilter, descFlag, descFilter);
    }

    public boolean anyNotOk() {
        return typeFlag == TypeListFilterState.NOT_OK || descFlag == TypeListFilterState.NOT_OK;
    }

    public boolean noneChanged() {
        return typeChanged == TypeListFlag.LOW_VALUES && descChanged == TypeListFlag.LOW_VALUES;
    }
}

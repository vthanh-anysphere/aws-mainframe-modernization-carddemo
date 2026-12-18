package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * The host variables of the WHERE clause shared by both cursors and the count (COTRTLIC.cbl:343-350, 1803-1815):
 * {@code (:WS-EDIT-TYPE-FLAG = '1' AND TR_TYPE = :WS-TYPE-CD-FILTER) OR :WS-EDIT-TYPE-FLAG <> '1'} and
 * {@code (:WS-EDIT-DESC-FLAG = '1' AND TR_DESCRIPTION LIKE TRIM(:WS-TYPE-DESC-FILTER)) OR :WS-EDIT-DESC-FLAG <> '1'}.
 */
@BusinessRule({"BR-COTRTLIC-010", "BR-COTRTLIC-011"})
public record CursorFilter(boolean byType, String typeCode, boolean byDescription, String descriptionPattern) {

    public static CursorFilter of(EditResult edits) {
        return new CursorFilter(edits.typeFilter() == FilterEdit.VALID, edits.typeCdFilter(),
                edits.descFilter() == FilterEdit.VALID, edits.typeDescFilter());
    }
}

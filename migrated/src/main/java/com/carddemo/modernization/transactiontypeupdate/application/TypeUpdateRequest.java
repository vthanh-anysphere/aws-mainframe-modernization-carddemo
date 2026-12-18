package com.carddemo.modernization.transactiontypeupdate.application;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateCommarea;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateKey;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateText;
import java.util.Optional;

/**
 * One key press of transaction CTTU: the attention key (EIBAID), the input fields of map CTRTUPA as RECEIVE MAP
 * stores them (TRTYPCDI X(2), TRTYDSCI X(50); a field the terminal did not send is LOW-VALUES), and the COMMAREA:
 * none (EIBCALEN = 0), the 160-byte CARDDEMO-COMMAREA of a caller's XCTL, or the area COTRTUPC returned last time
 * (CARDDEMO-COMMAREA followed by the program's own part).
 */
@BusinessRule({"BR-COTRTUPC-001", "BR-COTRTUPC-003", "BR-COTRTUPC-036"})
public record TypeUpdateRequest(
        TypeUpdateKey key,
        String typeCodeField,
        String descriptionField,
        Optional<CardDemoCommarea> commarea,
        Optional<TypeUpdateCommarea> programArea) {

    public TypeUpdateRequest {
        if (typeCodeField.length() != TypeUpdateCommarea.TYPE_WIDTH
                || descriptionField.length() != TypeUpdateCommarea.DESCRIPTION_WIDTH) {
            throw new IllegalArgumentException("map input fields keep their widths: TRTYPCDI X(2), TRTYDSCI X(50)");
        }
        if (programArea.isPresent() && commarea.isEmpty()) {
            throw new IllegalArgumentException("the program's area follows CARDDEMO-COMMAREA");
        }
    }

    /** The transaction typed at the terminal: no COMMAREA. */
    public static TypeUpdateRequest withoutCommarea(TypeUpdateKey key) {
        return new TypeUpdateRequest(key, notSent(TypeUpdateCommarea.TYPE_WIDTH), notSent(TypeUpdateCommarea.DESCRIPTION_WIDTH),
                Optional.empty(), Optional.empty());
    }

    /** XCTL from another program (the admin menu or the list), which passes only CARDDEMO-COMMAREA. */
    public static TypeUpdateRequest transferredFrom(TypeUpdateKey key, CardDemoCommarea commarea) {
        return new TypeUpdateRequest(key, notSent(TypeUpdateCommarea.TYPE_WIDTH), notSent(TypeUpdateCommarea.DESCRIPTION_WIDTH),
                Optional.of(commarea), Optional.empty());
    }

    /** A key press on the screen COTRTUPC sent, with the COMMAREA it returned. */
    public static TypeUpdateRequest keyPress(TypeUpdateKey key, String typeCodeField, String descriptionField,
            CardDemoCommarea commarea, TypeUpdateCommarea programArea) {
        return new TypeUpdateRequest(key, typeCodeField, descriptionField, Optional.of(commarea), Optional.of(programArea));
    }

    private static String notSent(int width) {
        return TypeUpdateText.lowValues(width);
    }
}

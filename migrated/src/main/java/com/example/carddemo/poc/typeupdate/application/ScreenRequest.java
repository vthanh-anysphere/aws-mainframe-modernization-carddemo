package com.example.carddemo.poc.typeupdate.application;

import com.example.carddemo.poc.typeupdate.domain.AidKey;
import com.example.carddemo.poc.typeupdate.domain.CardDemoArea;
import com.example.carddemo.poc.typeupdate.domain.ProgramState;
import com.example.carddemo.poc.typeupdate.domain.TypeDetails;
import java.util.Optional;

/**
 * One task of transaction CTTU: the COMMAREA the task was started with (empty when EIBCALEN is 0), the attention
 * key, and the input fields TRTYPCDI X(2) and TRTYDSCI X(50) of map CTRTUPA as RECEIVE MAP delivers them.
 */
public record ScreenRequest(Optional<Commarea> commarea, AidKey aid, String typeInput, String descriptionInput) {

    /** DFHCOMMAREA split as 0000-MAIN reads it (COTRTUPC.cbl:376-380). */
    public record Commarea(CardDemoArea cardDemo, ProgramState state) {
    }

    public ScreenRequest {
        if (typeInput.length() != TypeDetails.TYPE_LENGTH || descriptionInput.length() != TypeDetails.DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("TRTYPCDI is X(2) and TRTYDSCI is X(50)");
        }
    }
}

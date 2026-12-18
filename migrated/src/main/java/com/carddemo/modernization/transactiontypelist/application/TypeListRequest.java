package com.carddemo.modernization.transactiontypelist.application;

import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListKey;
import com.carddemo.modernization.transactiontypelist.domain.TypeListMapInput;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * One CTLI task: the key pressed (EIBAID), the COMMAREA passed in and the map fields the terminal sent.
 * An empty {@code commarea} is EIBCALEN = 0 (CTLI typed directly). An empty {@code programArea} with a common area
 * is a caller that passed only the 160-byte CARDDEMO-COMMAREA (XCTL from the menu or COTRTUPC); the program area is
 * then taken as initialised (OQ-6-5-TypeList). {@code now} is the task's clock value (FUNCTION CURRENT-DATE).
 */
public record TypeListRequest(
        TypeListKey key,
        Optional<CardDemoCommarea> commarea,
        Optional<TypeListCommarea> programArea,
        TypeListMapInput map,
        LocalDateTime now) {

    public static TypeListRequest directStart(TypeListKey key, LocalDateTime now) {
        return new TypeListRequest(key, Optional.empty(), Optional.empty(), TypeListMapInput.empty(), now);
    }

    public static TypeListRequest transferIn(TypeListKey key, CardDemoCommarea commarea, LocalDateTime now) {
        return new TypeListRequest(key, Optional.of(commarea), Optional.empty(), TypeListMapInput.empty(), now);
    }

    public static TypeListRequest returned(TypeListKey key, CardDemoCommarea commarea, TypeListCommarea programArea, TypeListMapInput map,
            LocalDateTime now) {
        return new TypeListRequest(key, Optional.of(commarea), Optional.of(programArea), map, now);
    }
}

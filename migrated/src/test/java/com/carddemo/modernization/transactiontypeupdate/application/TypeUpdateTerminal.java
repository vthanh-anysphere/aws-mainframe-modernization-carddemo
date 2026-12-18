package com.carddemo.modernization.transactiontypeupdate.application;

import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateCommarea;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateKey;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateScreen;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateText;
import java.time.LocalDateTime;

/**
 * A 3270 user of CTTU: every field of map CTRTUPA is sent with FSET, so each key press returns what the screen
 * shows, except what the user typed into an unprotected field. Keeps the COMMAREA between key presses as CICS does.
 */
final class TypeUpdateTerminal {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 7, 14, 5, 9);

    private final TypeUpdateTransaction transaction;
    private TypeUpdateResult last;

    TypeUpdateTerminal(TypeUpdateStore store) {
        this.transaction = new TypeUpdateTransaction(store, () -> NOW);
    }

    /** The transaction id typed on a clear screen. */
    TypeUpdateResult.Shown typeTransactionId() {
        return shown(TypeUpdateRequest.withoutCommarea(TypeUpdateKey.ENTER));
    }

    /** XCTL from a menu or list program with the first-entry flag set. */
    TypeUpdateResult.Shown arriveFrom(String program, String tranid) {
        CardDemoCommarea c = CardDemoCommarea.initial().withNavigation(tranid, program, "CTTU", "COTRTUPC")
                .withUserType(CardDemoCommarea.USER_TYPE_ADMIN).withPgmContext(CardDemoCommarea.PGM_ENTER);
        return shown(TypeUpdateRequest.transferredFrom(TypeUpdateKey.ENTER, c));
    }

    /** A key with the fields as displayed. */
    TypeUpdateResult press(TypeUpdateKey key) {
        TypeUpdateScreen s = screen();
        return press(key, s.typeCode(), s.description());
    }

    /** Type a code into the code field (when it is unprotected) and press the key. */
    TypeUpdateResult typeCode(TypeUpdateKey key, String code) {
        TypeUpdateScreen s = screen();
        return press(key, s.typeCodeEditable() ? TypeUpdateText.fit(code, 2) : s.typeCode(), s.description());
    }

    /** Type a description (when it is unprotected) and press the key. */
    TypeUpdateResult typeDescription(TypeUpdateKey key, String description) {
        TypeUpdateScreen s = screen();
        return press(key, s.typeCode(), s.descriptionEditable() ? TypeUpdateText.fit(description, 50) : s.description());
    }

    /** Send these field contents, whatever the attributes (what RECEIVE MAP returns is not checked, BR-COTRTUPC-036). */
    TypeUpdateResult press(TypeUpdateKey key, String typeField, String descriptionField) {
        TypeUpdateResult.Shown s = (TypeUpdateResult.Shown) last;
        last = transaction.handle(TypeUpdateRequest.keyPress(key, typeField, descriptionField, s.commarea(), s.programArea()));
        return last;
    }

    TypeUpdateResult.Shown pressShown(TypeUpdateKey key) {
        return (TypeUpdateResult.Shown) press(key);
    }

    TypeUpdateResult.Shown typeCodeShown(String code) {
        return (TypeUpdateResult.Shown) typeCode(TypeUpdateKey.ENTER, code);
    }

    TypeUpdateResult.Shown typeDescriptionShown(String description) {
        return (TypeUpdateResult.Shown) typeDescription(TypeUpdateKey.ENTER, description);
    }

    TypeUpdateResult last() {
        return last;
    }

    TypeUpdateScreen screen() {
        return ((TypeUpdateResult.Shown) last).screen();
    }

    TypeUpdateCommarea area() {
        return ((TypeUpdateResult.Shown) last).programArea();
    }

    private TypeUpdateResult.Shown shown(TypeUpdateRequest request) {
        last = transaction.handle(request);
        return (TypeUpdateResult.Shown) last;
    }
}

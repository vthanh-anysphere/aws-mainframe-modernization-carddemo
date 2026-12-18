package com.carddemo.modernization.transactiontypelist.application;

import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListKey;
import com.carddemo.modernization.transactiontypelist.domain.TypeListMapInput;
import com.carddemo.modernization.transactiontypelist.domain.TypeListScreen;
import com.carddemo.modernization.transactiontypelist.domain.TypeListText;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A 3270 user for the tests: it sends back what the last screen showed, plus whatever the test typed, and carries
 * the COMMAREA of the last reply into the next task, as CICS does after RETURN TRANSID.
 */
final class TypeListTerminal {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 14, 5, 9);

    final TypeListFakeStore store;
    final TypeListInteraction program;
    TypeListReply last;
    private String typeFilter;
    private String descFilter;
    private final String[] selects = new String[7];
    private final String[] descriptions = new String[7];

    TypeListTerminal(TypeListFakeStore store) {
        this.store = store;
        this.program = new TypeListInteraction(store);
    }

    TypeListReply start() {
        last = program.handle(TypeListRequest.directStart(TypeListKey.ENTER, NOW));
        return last;
    }

    TypeListReply fromMenu() {
        CardDemoCommarea menu = CardDemoCommarea.initial().withNavigation("CA00", "COADM01C", "    ", " ".repeat(8))
                .withUserType(CardDemoCommarea.USER_TYPE_ADMIN).withPgmContext(CardDemoCommarea.PGM_ENTER);
        last = program.handle(TypeListRequest.transferIn(TypeListKey.ENTER, menu, NOW));
        return last;
    }

    TypeListTerminal typeFilter(String value) {
        typeFilter = value;
        return this;
    }

    TypeListTerminal descFilter(String value) {
        descFilter = value;
        return this;
    }

    TypeListTerminal select(int row, String code) {
        selects[row - 1] = code;
        return this;
    }

    TypeListTerminal description(int row, String text) {
        descriptions[row - 1] = text;
        return this;
    }

    TypeListMapInput map() {
        TypeListScreen s = last.screen().orElseThrow();
        List<TypeListMapInput.Row> rows = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            TypeListScreen.Row r = s.row(i);
            String sel = selects[i - 1] != null ? selects[i - 1] : r.trtsel().value();
            String desc = descriptions[i - 1] != null ? descriptions[i - 1] : r.trtypd().value();
            rows.add(TypeListMapInput.Row.of(sel, r.trttyp().value(), desc));
        }
        String type = typeFilter != null ? TypeListText.pad(typeFilter, 2) : TypeListText.pad(s.trtype().value(), 2);
        String desc = descFilter != null ? TypeListText.pad(descFilter, 50) : TypeListText.pad(s.trdesc().value(), 50);
        return new TypeListMapInput(type, desc, rows);
    }

    TypeListReply press(TypeListKey key) {
        TypeListRequest request = TypeListRequest.returned(key, last.commarea().orElseThrow(), last.programArea().orElseThrow(), map(), NOW);
        typeFilter = null;
        descFilter = null;
        Arrays.fill(selects, null);
        Arrays.fill(descriptions, null);
        last = program.handle(request);
        return last;
    }

    TypeListScreen screen() {
        return last.screen().orElseThrow();
    }

    String errorLine() {
        return screen().errmsg().stripTrailing();
    }

    String infoLine() {
        return screen().infomsg().value().strip();
    }

    String code(int row) {
        return screen().row(row).trttyp().value();
    }

    String description(int row) {
        return screen().row(row).trtypd().value().stripTrailing();
    }
}

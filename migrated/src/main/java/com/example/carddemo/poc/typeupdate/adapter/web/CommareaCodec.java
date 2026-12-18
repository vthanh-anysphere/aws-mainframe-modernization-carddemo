package com.example.carddemo.poc.typeupdate.adapter.web;

import com.example.carddemo.platform.cobol.RecordLayout;
import com.example.carddemo.poc.typeupdate.application.ScreenRequest;
import com.example.carddemo.poc.typeupdate.domain.CardDemoArea;
import com.example.carddemo.poc.typeupdate.domain.ChangeAction;
import com.example.carddemo.poc.typeupdate.domain.ProgramState;
import com.example.carddemo.poc.typeupdate.domain.TypeDetails;
import com.example.carddemo.shared.adapter.record.CopybookLayouts;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/**
 * DFHCOMMAREA of CTTU as bytes: CARDDEMO-COMMAREA (160 bytes, shared layout) followed by WS-THIS-PROGCOMMAREA
 * (105 bytes), inside the 2000-byte WS-COMMAREA the program returns (COTRTUPC.cbl:336, 559-571). The program's own
 * part is kept one character per byte (ISO-8859-1) so LOW-VALUES and any other byte survive a round trip.
 */
public final class CommareaCodec {

    /** WS-COMMAREA PIC X(2000). */
    public static final int LENGTH = 2000;
    private static final RecordLayout CARD_DEMO = CopybookLayouts.CARDDEMO_COMMAREA;
    private static final int STATE_OFFSET = CARD_DEMO.length();

    private CommareaCodec() {
    }

    public static RecordLayout cardDemoLayout() {
        return CARD_DEMO;
    }

    /**
     * EIBCALEN 0 is no COMMAREA. A shorter area (COTRTLIC and COADM01C pass only the 160-byte CardDemo part) is read
     * as if the bytes after it were LOW-VALUES (assumption, MIGRATION_NOTES.md).
     */
    public static Optional<ScreenRequest.Commarea> decode(byte[] commarea) {
        if (commarea.length == 0) {
            return Optional.empty();
        }
        byte[] full = Arrays.copyOf(commarea, Math.max(commarea.length, STATE_OFFSET + ProgramState.LENGTH));
        CardDemoArea cardDemo = new CardDemoArea(CARD_DEMO.read(Arrays.copyOfRange(full, 0, STATE_OFFSET)));
        String state = new String(full, STATE_OFFSET, ProgramState.LENGTH, StandardCharsets.ISO_8859_1);
        int type = TypeDetails.TYPE_LENGTH;
        int description = TypeDetails.DESCRIPTION_LENGTH;
        TypeDetails old = new TypeDetails(state.substring(1, 1 + type), state.substring(1 + type, 1 + type + description));
        int newStart = 1 + type + description;
        TypeDetails entered = new TypeDetails(state.substring(newStart, newStart + type),
                state.substring(newStart + type, newStart + type + description));
        return Optional.of(new ScreenRequest.Commarea(cardDemo, new ProgramState(new ChangeAction(state.charAt(0)), old, entered)));
    }

    /** COMMON-RETURN: WS-COMMAREA after INITIALIZE (spaces) with both parts moved in. */
    public static byte[] encode(CardDemoArea cardDemo, ProgramState state) {
        byte[] out = new byte[LENGTH];
        Arrays.fill(out, (byte) ' ');
        byte[] area = cardDemo.area().toBytes();
        System.arraycopy(area, 0, out, 0, area.length);
        String own = state.action().code() + state.oldDetails().type() + state.oldDetails().description()
                + state.newDetails().type() + state.newDetails().description();
        byte[] ownBytes = own.getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(ownBytes, 0, out, STATE_OFFSET, ownBytes.length);
        return out;
    }
}

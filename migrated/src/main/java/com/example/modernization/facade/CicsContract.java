package com.example.modernization.facade;

import com.example.modernization.shared.record.CardDemoCommArea;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The one contract every migrated CICS screen program uses (see migrated/MIGRATION_NOTES.md,
 * "CICS facade contract"). A pseudo-conversational interaction is one {@link Request} in and one
 * {@link Response} out; the facade keeps nothing between calls, as CICS RETURN TRANSID COMMAREA.
 *
 * <ul>
 *   <li>Map fields are named by their BMS field name without the I/O suffix
 *       (TRTYPE, not TRTYPEI/TRTYPEO).</li>
 *   <li>Attributes are BMS words: PROT, UNPROT, ASKIP, NUM, BRT, NORM, DRK, FSET.
 *       Colours are BMS colour names (RED, GREEN, BLUE, NEUTRAL, ...). {@code cursor=true}
 *       marks the field that received MOVE -1 TO ...L (cursor position).</li>
 *   <li>AIDs are ENTER, CLEAR, PA1..PA3, PF1..PF24 as typed by the user; programs apply their
 *       own PF13-PF24 folding.</li>
 *   <li>{@code programState} is the program's own COMMAREA extension (the bytes after
 *       CARDDEMO-COMMAREA), as a program-specific record serialised to a map.</li>
 * </ul>
 */
public final class CicsContract {
    private CicsContract() {}

    public record Request(
            String transactionId,
            String aid,
            CardDemoCommArea commarea,
            Map<String, Object> programState,
            Map<String, String> fields) {

        public boolean firstEntry() {
            return commarea == null;
        }

        public String field(String name) {
            return fields == null ? null : fields.get(name);
        }
    }

    public record FieldOut(String value, Set<String> attributes, String color, boolean cursor) {
        public static FieldOut of(String value) {
            return new FieldOut(value, Set.of(), null, false);
        }
    }

    /** What the program did at the end of the interaction. */
    public enum Ending {
        /** EXEC CICS RETURN TRANSID(...) COMMAREA(...): screen sent, wait for the user. */
        RETURN_TRANSID,
        /** EXEC CICS XCTL PROGRAM(...): control passes to another program. */
        XCTL,
        /** EXEC CICS SEND TEXT ... RETURN without TRANSID: conversation ends. */
        END,
        /** EXEC CICS ABEND. */
        ABEND
    }

    public record Response(
            Ending ending,
            String nextTransactionId,
            String xctlProgram,
            String mapset,
            String map,
            CardDemoCommArea commarea,
            Map<String, Object> programState,
            Map<String, FieldOut> fields,
            String text,
            String abendCode) {

        public static Builder builder() {
            return new Builder();
        }
    }

    public static final class Builder {
        private Ending ending = Ending.RETURN_TRANSID;
        private String nextTransactionId;
        private String xctlProgram;
        private String mapset;
        private String map;
        private CardDemoCommArea commarea;
        private Map<String, Object> programState = new LinkedHashMap<>();
        private final Map<String, FieldOut> fields = new LinkedHashMap<>();
        private String text;
        private String abendCode;

        public Builder ending(Ending e) { this.ending = e; return this; }
        public Builder nextTransactionId(String t) { this.nextTransactionId = t; return this; }
        public Builder xctl(String program) { this.ending = Ending.XCTL; this.xctlProgram = program; return this; }
        public Builder map(String mapset, String map) { this.mapset = mapset; this.map = map; return this; }
        public Builder commarea(CardDemoCommArea c) { this.commarea = c; return this; }
        public Builder programState(Map<String, Object> s) { this.programState = new LinkedHashMap<>(s); return this; }
        public Builder field(String name, FieldOut f) { this.fields.put(name, f); return this; }
        public Builder text(String t) { this.text = t; return this; }
        public Builder abend(String code) { this.ending = Ending.ABEND; this.abendCode = code; return this; }

        public Response build() {
            return new Response(ending, nextTransactionId, xctlProgram, mapset, map, commarea,
                    programState, fields, text, abendCode);
        }
    }

    /** A migrated CICS program. */
    public interface CicsProgram {
        String programId();

        String transactionId();

        Response handle(Request request);
    }
}

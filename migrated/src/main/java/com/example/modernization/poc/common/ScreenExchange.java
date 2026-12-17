package com.example.modernization.poc.common;

import com.example.modernization.shared.record.CardDemoCommarea;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One CICS pseudo-conversational exchange at the COMMAREA and BMS-map boundary: the key the
 * user pressed (EIBAID), the map's input fields, and the COMMAREA (common part from COCOM01Y plus
 * the program's own state, opaque to callers). The reply carries the output map fields, the
 * COMMAREA to pass back, and either RETURN TRANSID (stay on this screen) or XCTL (go elsewhere).
 */
public final class ScreenExchange {
    private ScreenExchange() {}

    public enum Aid { ENTER, CLEAR, PA1, PA2, PF1, PF2, PF3, PF4, PF5, PF6, PF7, PF8, PF9, PF10, PF11, PF12 }

    public record Request(Aid aid, Map<String, String> fields, CardDemoCommarea commarea, Object programState,
                          boolean firstEntry) {
        public String field(String name) {
            String v = fields == null ? null : fields.get(name);
            return v == null ? "" : v;
        }
    }

    public enum Next { RETURN_TRANSID, XCTL, RETURN_END, ABEND }

    public record Response(Next next, String transid, String program, Map<String, String> fields,
                           CardDemoCommarea commarea, Object programState, String abendCode, String plainText) {

        public static Response returnTransid(String transid, LinkedHashMap<String, String> fields,
                                             CardDemoCommarea c, Object state) {
            return new Response(Next.RETURN_TRANSID, transid, null, fields, c, state, null, null);
        }

        public static Response xctl(String program, CardDemoCommarea c) {
            return new Response(Next.XCTL, null, program, Map.of(), c, null, null, null);
        }
    }
}

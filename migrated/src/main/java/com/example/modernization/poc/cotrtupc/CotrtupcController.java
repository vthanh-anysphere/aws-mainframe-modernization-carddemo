package com.example.modernization.poc.cotrtupc;

import com.example.modernization.poc.common.ScreenExchange.Request;
import com.example.modernization.poc.common.ScreenExchange.Response;
import com.example.modernization.shared.BusinessRule;
import com.example.modernization.shared.record.CardDemoCommarea;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * CICS-to-REST facade for transaction CTTU: one POST is one pseudo-conversational task. The
 * client sends the key it pressed and the map's input fields, and echoes back the COMMAREA and
 * programState from the previous reply (RETURN TRANSID CTTU). A reply with next=XCTL hands the
 * COMMAREA to another program; next=ABEND carries the abend code and the raw ABEND-DATA text.
 */
@RestController
@RequestMapping("/api/cics")
public class CotrtupcController {

    /**
     * @param aid        EIBAID as a key name: ENTER, CLEAR, PA1, PA2, PF1-PF24
     * @param fields     input fields keyed by symbolic name without the I suffix (TRTYPCD, TRTYDSC)
     * @param commarea   CARDDEMO-COMMAREA (COCOM01Y); null means EIBCALEN = 0
     * @param firstEntry true for a task started without a COMMAREA (EIBCALEN = 0)
     */
    public record CttuRequest(String aid, Map<String, String> fields, CardDemoCommarea commarea,
                              CotrtupcState programState, boolean firstEntry) {}

    private final Cotrtupc program;

    public CotrtupcController(Cotrtupc program) {
        this.program = program;
    }

    @PostMapping("/CTTU")
    @BusinessRule("BR-COTRTUPC-020")
    public Response cttu(@RequestBody CttuRequest body) {
        return program.handle(new Request(Cotrtupc.eibaid(body.aid()), body.fields(), body.commarea(),
                body.programState(), body.firstEntry()));
    }
}

package com.example.modernization.poc.cotrtlic;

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
 * CICS-to-REST facade for transaction CTLI: one POST is one pseudo-conversational exchange. The
 * client sends back the {@code commarea} and {@code programState} it received, plus the map input
 * fields (BMS names without the I suffix). {@code aid} accepts ENTER, CLEAR, PA1-PA2 and PF1-PF24.
 */
@RestController
@RequestMapping("/api/cics")
public class CotrtlicController {

    public record CtliRequest(String aid, Map<String, String> fields, CardDemoCommarea commarea,
                              CotrtlicState programState, boolean firstEntry) {}

    private final Cotrtlic program;

    public CotrtlicController(Cotrtlic program) {
        this.program = program;
    }

    @PostMapping("/CTLI")
    @BusinessRule("BR-COTRTLIC-002")
    @BusinessRule("BR-COTRTLIC-040")
    public Response ctli(@RequestBody CtliRequest body) {
        return program.handle(new Request(Cotrtlic.storePfKey(body.aid()), body.fields(), body.commarea(),
                body.programState(), body.firstEntry()));
    }
}

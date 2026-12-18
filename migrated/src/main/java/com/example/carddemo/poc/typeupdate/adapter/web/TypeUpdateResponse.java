package com.example.carddemo.poc.typeupdate.adapter.web;

import com.example.carddemo.poc.typeupdate.application.ScreenReply;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput;
import java.util.Base64;

/**
 * How the task ended. {@code SEND_MAP}: the screen and the COMMAREA for the next task (Base64, 2000 bytes).
 * {@code XCTL}: the program to transfer to and the CardDemo area it receives (Base64, 160 bytes).
 * {@code ABEND}: the ABEND-DATA text sent to the terminal and the abend code.
 */
public record TypeUpdateResponse(String outcome, ScreenOutput screen, String commarea, String program, String abendData,
                                 String abcode) {

    public static TypeUpdateResponse of(ScreenReply reply) {
        return switch (reply) {
            case ScreenReply.SendMap send -> new TypeUpdateResponse("SEND_MAP", send.screen(),
                    Base64.getEncoder().encodeToString(CommareaCodec.encode(send.cardDemo(), send.state())), null, null, null);
            case ScreenReply.Transferred xctl -> new TypeUpdateResponse("XCTL", null,
                    Base64.getEncoder().encodeToString(xctl.handOff().commarea().area().toBytes()), xctl.handOff().program(), null, null);
            case ScreenReply.Abended abend -> new TypeUpdateResponse("ABEND", null, null, null, abend.abendData().sent(), abend.abcode());
        };
    }
}

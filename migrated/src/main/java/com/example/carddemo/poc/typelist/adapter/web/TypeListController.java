package com.example.carddemo.poc.typelist.adapter.web;

import com.example.carddemo.poc.typelist.adapter.TypeListConfiguration;
import com.example.carddemo.poc.typelist.adapter.record.TypeListCommarea;
import com.example.carddemo.poc.typelist.application.ListTransactionTypes;
import com.example.carddemo.poc.typelist.application.TypeListReply;
import com.example.carddemo.poc.typelist.application.TypeListRequest;
import com.example.carddemo.poc.typelist.domain.AttentionKey;
import com.example.carddemo.poc.typelist.domain.ListScreenInput;
import com.example.carddemo.poc.typelist.domain.ListScreenOutput;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The CTLI task over HTTP. The COMMAREA travels as its 2000 characters (empty on the first call, EIBCALEN 0), the
 * key as its DFHAID name, and the map fields at their BMS widths.
 */
@ConditionalOnProperty(TypeListConfiguration.JDBC_URL)
@RestController
public class TypeListController {

    /** Body of one task. */
    public record Request(String commarea, AttentionKey key, ListScreenInput screen) {
    }

    /** MAP with screen and commarea, XCTL with program and commarea, or TEXT with the 800-byte message. */
    public record Reply(String kind, ListScreenOutput screen, String commarea, String program, String text) {
    }

    private final ListTransactionTypes transaction;
    private final Clock clock;

    public TypeListController(ListTransactionTypes transaction, Clock typeListClock) {
        this.transaction = transaction;
        this.clock = typeListClock;
    }

    @PostMapping("/transaction-types/list")
    public Reply handle(@RequestBody Request body) {
        byte[] commarea = body.commarea() == null ? new byte[0] : body.commarea().getBytes(StandardCharsets.US_ASCII);
        ListScreenInput screen = body.screen() == null ? ListScreenInput.lowValues() : body.screen();
        TypeListReply reply = transaction.handle(new TypeListRequest(commarea.length, TypeListCommarea.session(commarea),
                TypeListCommarea.state(commarea), body.key(), screen, LocalDateTime.now(clock)));
        return switch (reply) {
            case TypeListReply.SendMap map -> new Reply("MAP", map.screen(),
                    new String(TypeListCommarea.encode(map.session(), map.state()), StandardCharsets.US_ASCII), "", "");
            case TypeListReply.Transfer xctl -> new Reply("XCTL", null,
                    new String(xctl.handoff().commarea().area().toBytes(), StandardCharsets.US_ASCII), xctl.handoff().program(), "");
            case TypeListReply.SendText text -> new Reply("TEXT", null, "", "", text.text());
        };
    }
}

package com.carddemo.modernization.reference.settlement.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The payment lifecycle as an explicit state machine instead of flag bytes tested across paragraphs.
 * {@link #transitions()} is the source for the statechart evidence, so the picture reviewers approve is the code.
 */
public final class SettlementMachine {

    public record Transition(SettlementState from, SettlementEvent event, SettlementState to) {
    }

    private SettlementMachine() {
    }

    public static Optional<SettlementState> next(SettlementState from, SettlementEvent event) {
        SettlementState to = switch (from) {
            case PENDING -> switch (event) {
                case AUTHORISE -> SettlementState.AUTHORISED;
                case REJECT -> SettlementState.REJECTED;
                default -> null;
            };
            case AUTHORISED -> switch (event) {
                case SETTLE -> SettlementState.SETTLED;
                case REVERSE -> SettlementState.REVERSED;
                default -> null;
            };
            case SETTLED -> event == SettlementEvent.REVERSE ? SettlementState.REVERSED : null;
            case REVERSED, REJECTED -> null;
        };
        return Optional.ofNullable(to);
    }

    /** Every allowed transition, in enum order. */
    public static List<Transition> transitions() {
        List<Transition> out = new ArrayList<>();
        for (SettlementState from : SettlementState.values()) {
            for (SettlementEvent event : SettlementEvent.values()) {
                next(from, event).ifPresent(to -> out.add(new Transition(from, event, to)));
            }
        }
        return List.copyOf(out);
    }

    /** A Mermaid stateDiagram of {@link #transitions()}, for the statechart evidence artifact. */
    public static String mermaid() {
        StringBuilder sb = new StringBuilder("stateDiagram-v2\n    [*] --> PENDING\n");
        for (Transition t : transitions()) {
            sb.append("    ").append(t.from()).append(" --> ").append(t.to()).append(" : ").append(t.event()).append('\n');
        }
        sb.append("    REVERSED --> [*]\n    REJECTED --> [*]\n");
        return sb.toString();
    }
}

package com.carddemo.modernization.reference.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SettlementMachineTest {

    @Test
    @DisplayName("REF-SETTLE-001 only the listed transitions exist; terminal states accept nothing")
    void transitionTableIsExactlyTheStatechart() {
        assertThat(SettlementMachine.transitions()).containsExactly(
                new SettlementMachine.Transition(SettlementState.PENDING, SettlementEvent.AUTHORISE, SettlementState.AUTHORISED),
                new SettlementMachine.Transition(SettlementState.PENDING, SettlementEvent.REJECT, SettlementState.REJECTED),
                new SettlementMachine.Transition(SettlementState.AUTHORISED, SettlementEvent.SETTLE, SettlementState.SETTLED),
                new SettlementMachine.Transition(SettlementState.AUTHORISED, SettlementEvent.REVERSE, SettlementState.REVERSED),
                new SettlementMachine.Transition(SettlementState.SETTLED, SettlementEvent.REVERSE, SettlementState.REVERSED));
        assertThat(SettlementMachine.mermaid()).startsWith("stateDiagram-v2\n").contains("PENDING --> AUTHORISED : AUTHORISE");
    }
}

package com.example.carddemo.poc.typelist.adapter.memory;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InMemoryTransactionTypeListTest {

    @Test
    @DisplayName("BR-COTRTLIC-011 LIKE without an escape character: % and _ are wildcards, everything else literal")
    void like() {
        // DB2LTTYP.ctl:20 AUTHORIZATION
        assertThat(InMemoryTransactionTypeList.like("AUTHORIZATION", "%ORIZ%")).isTrue();
        assertThat(InMemoryTransactionTypeList.like("AUTHORIZATION", "%oriz%")).isFalse();
        assertThat(InMemoryTransactionTypeList.like("AUTHORIZATION", "%A_THOR%")).isTrue();
        assertThat(InMemoryTransactionTypeList.like("A.B", "%.%")).isTrue();
        assertThat(InMemoryTransactionTypeList.like("AXB", "%.%")).isFalse();
    }
}

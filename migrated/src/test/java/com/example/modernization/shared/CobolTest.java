package com.example.modernization.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.common.Cobol;
import org.junit.jupiter.api.Test;

class CobolTest {
    @Test
    void floatingMinusEditsLikePicMinusMinusMinusMinus9() {
        assertThat(Cobol.floatingMinus(-803, 5)).isEqualTo(" -803");
        assertThat(Cobol.floatingMinus(100, 5)).isEqualTo("  100");
        assertThat(Cobol.floatingMinus(0, 5)).isEqualTo("    0");
        assertThat(Cobol.floatingMinus(-12345, 5)).isEqualTo("-2345");
    }

    @Test
    void stringIntoOverwritesFromTheLeftAndKeepsTheRest() {
        assertThat(Cobol.stringInto("ABCDEFGH", "xy")).isEqualTo("xyCDEFGH");
        assertThat(Cobol.stringInto("ABC", "wxyz")).isEqualTo("wxy");
    }

    @Test
    void picPadsAndTruncates() {
        assertThat(Cobol.pic("AB", 4)).isEqualTo("AB  ");
        assertThat(Cobol.pic("ABCDE", 4)).isEqualTo("ABCD");
    }
}

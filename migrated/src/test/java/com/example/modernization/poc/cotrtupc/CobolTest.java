package com.example.modernization.poc.cotrtupc;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CobolTest {

    @Test
    @DisplayName("BR-COTRTUPC-004 TEST-NUMVAL accepts sign before or after and a decimal point")
    void testNumval() {
        for (String ok : new String[] {"5 ", " 5", "-7", "7-", "+1", "1+", "1.", ".5", "00", "99"}) {
            assertThat(Cobol.testNumval(ok)).as(ok).isTrue();
        }
        for (String bad : new String[] {"A1", "1A", "..", ". ", "+ ", "--", "1 2", "\0 ", "1,"}) {
            assertThat(Cobol.testNumval(bad)).as(bad).isFalse();
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-004 NUMVAL into PIC 9(2) drops fraction and sign")
    void numvalIntoPic92() {
        assertThat(Cobol.nine2(Cobol.numval("-7"))).isEqualTo("07");
        assertThat(Cobol.nine2(Cobol.numval("7-"))).isEqualTo("07");
        assertThat(Cobol.nine2(Cobol.numval(".5"))).isEqualTo("00");
        assertThat(Cobol.nine2(Cobol.numval("1."))).isEqualTo("01");
        assertThat(Cobol.numval(".5")).isEqualByComparingTo(new BigDecimal("0.5"));
        assertThat(Cobol.numval("-0").signum()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-010 SQLCODE edited as PIC ----9 and SQLERRM carries its two length bytes")
    void sqlcodeAndSqlerrm() {
        assertThat(Cobol.dispSqlcode(0)).isEqualTo("    0");
        assertThat(Cobol.dispSqlcode(100)).isEqualTo("  100");
        assertThat(Cobol.dispSqlcode(-911)).isEqualTo(" -911");
        assertThat(Cobol.dispSqlcode(-532)).isEqualTo(" -532");
        String e = Cobol.sqlerrm("abc");
        assertThat(e).hasSize(72).startsWith("\0\u0003abc");
        assertThat(Cobol.sqlerrm("y".repeat(80)).charAt(1)).isEqualTo((char) 70);
    }

    @Test
    @DisplayName("BR-COTRTUPC-022 STRING overlays from position 1 and truncates at the target length")
    void stringInto() {
        assertThat(Cobol.stringInto("Update of record failed  ", "Err", ":")).isEqualTo("Err:te of record failed  ");
        assertThat(Cobol.stringInto("12345", "abcdefg")).isEqualTo("abcde");
    }

    @Test
    @DisplayName("BR-COTRTUPC-005 TRIM removes spaces only and an all-space value trims to length 0")
    void trim() {
        assertThat(Cobol.trim("   ")).isEmpty();
        assertThat(Cobol.trim("  a b  ")).isEqualTo("a b");
        assertThat(Cobol.trim("\0 ")).isEqualTo("\0");
    }
}

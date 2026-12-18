package com.example.carddemo.platform.cobol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

class IntrinsicsTest {

    @Test
    void trimRemovesSpacesOnly() {
        assertThat(Intrinsics.trim("  5 ")).isEqualTo("5");
        assertThat(Intrinsics.trim("    ")).isEmpty();
        assertThat(Intrinsics.trim("\u0000\u0000")).isEqualTo("\u0000\u0000");
        assertThat(Intrinsics.trim("\tA ")).isEqualTo("\tA");
    }

    @Test
    void upperCaseChangesAsciiLettersOnly() {
        assertThat(Intrinsics.upperCase("Purchase 1")).isEqualTo("PURCHASE 1");
        assertThat(Intrinsics.upperCase("\u00e9a")).isEqualTo("\u00e9A");
    }

    @Test
    void testNumvalAcceptsTheNumvalFormats() {
        for (String ok : new String[] {"5 ", " 5", "05", "-1", "+1", "1-", "1+", "1.", ".5", " 1.5 CR", "2db", "- 3"}) {
            assertThat(Intrinsics.testNumval(ok)).as(ok).isZero();
        }
        assertThat(Intrinsics.testNumval("AB")).isEqualTo(1);
        assertThat(Intrinsics.testNumval("1A")).isEqualTo(2);
        assertThat(Intrinsics.testNumval("1 2")).isEqualTo(3);
        assertThat(Intrinsics.testNumval("+")).isEqualTo(2);
        assertThat(Intrinsics.testNumval(". ")).isEqualTo(2);
        assertThat(Intrinsics.testNumval("-1-")).isEqualTo(3);
        assertThat(Intrinsics.testNumval("5\u0000")).isEqualTo(2);
    }

    @Test
    void numvalKeepsSignAndFraction() {
        assertThat(Intrinsics.numval("5 ")).isEqualByComparingTo("5");
        assertThat(Intrinsics.numval("-1")).isEqualByComparingTo("-1");
        assertThat(Intrinsics.numval(".5")).isEqualByComparingTo("0.5");
        assertThat(Intrinsics.numval("1.")).isEqualByComparingTo("1");
        assertThat(Intrinsics.numval("12CR")).isEqualByComparingTo("-12");
        assertThatThrownBy(() -> Intrinsics.numval("AB")).isInstanceOf(InvalidNumericDataException.class);
    }

    @Property
    void numvalOfAnIntegerRoundTrips(@ForAll @IntRange(min = -99999, max = 99999) int value) {
        assertThat(Intrinsics.testNumval(Integer.toString(value))).isZero();
        assertThat(Intrinsics.numval(Integer.toString(value))).isEqualByComparingTo(BigDecimal.valueOf(value));
    }
}

package com.example.carddemo.platform.cobol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.StringLength;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AlphanumericTest {

    @Test
    @DisplayName("TRIM removes spaces only; LOW-VALUES survive, unlike String.trim")
    void trimKeepsLowValues() {
        String low = Alphanumeric.lowValues(3);
        assertThat(Alphanumeric.trim("  AB C  ")).isEqualTo("AB C");
        assertThat(Alphanumeric.trim(low)).isEqualTo(low);
        assertThat(low.trim()).isEmpty();
        assertThat(Alphanumeric.trim("     ")).isEmpty();
    }

    @Test
    @DisplayName("MOVE pads with spaces and cuts on the right; comparison pads the shorter operand")
    void moveAndCompare() {
        assertThat(Alphanumeric.move("*", 7)).isEqualTo("*      ");
        assertThat(Alphanumeric.move("ABCDEF", 3)).isEqualTo("ABC");
        assertThat(Alphanumeric.equal("0", "0 ")).isTrue();
        assertThat(Alphanumeric.equal("0", "00")).isFalse();
    }

    @Test
    @DisplayName("figurative constants, NUMERIC class test, UPPER-CASE and INSPECT CONVERTING")
    void figurativesAndFunctions() {
        assertThat(Alphanumeric.isSpaces("  ")).isTrue();
        assertThat(Alphanumeric.isLowValues(Alphanumeric.lowValues(2))).isTrue();
        assertThat(Alphanumeric.isZeros("00")).isTrue();
        assertThat(Alphanumeric.isNumeric("07")).isTrue();
        assertThat(Alphanumeric.isNumeric("1 ")).isFalse();
        assertThat(Alphanumeric.isNumeric("")).isFalse();
        assertThat(Alphanumeric.upperCase("Purchase-1é")).isEqualTo("PURCHASE-1é");
        assertThat(Alphanumeric.convert("A-b", "Ab", "  ")).isEqualTo(" - ");
        assertThatThrownBy(() -> Alphanumeric.convert("x", "ab", "a")).isInstanceOf(IllegalArgumentException.class);
    }

    @Property
    void moveAlwaysHasTheReceivingLength(@ForAll @StringLength(max = 80) String value, @ForAll @IntRange(min = 1, max = 80) int length) {
        String moved = Alphanumeric.move(value, length);
        assertThat(moved).hasSize(length);
        assertThat(Alphanumeric.equal(moved, value.length() > length ? value.substring(0, length) : value)).isTrue();
    }
}

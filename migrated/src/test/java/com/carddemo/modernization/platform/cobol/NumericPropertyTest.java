package com.carddemo.modernization.platform.cobol;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.BigInteger;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

/**
 * Invariants of the numeric primitives over generated pictures and values. Example tests pin known outputs;
 * these properties cover the whole input space the legacy data can reach.
 */
class NumericPropertyTest {

    @Property
    void truncationNeverIncreasesMagnitudeAndRoundingMovesAtMostHalfAUnit(@ForAll("values") BigDecimal value, @ForAll @IntRange(min = 0, max = 4) int scale) {
        PicNumber pic = PicNumber.signed(18, scale);
        BigDecimal truncated = pic.store(value, CobolRounding.TRUNCATION).amount();
        BigDecimal rounded = pic.store(value, CobolRounding.NEAREST_AWAY_FROM_ZERO).amount();
        BigDecimal unit = BigDecimal.ONE.movePointLeft(scale);
        assertThat(truncated.abs()).isLessThanOrEqualTo(value.abs());
        assertThat(value.subtract(truncated).abs()).isLessThan(unit);
        assertThat(value.subtract(rounded).abs().multiply(BigDecimal.valueOf(2))).isLessThanOrEqualTo(unit);
        assertThat(truncated.signum() * value.signum()).isGreaterThanOrEqualTo(0);
    }

    @Property
    void storeAlwaysProducesAValueOfThePicture(@ForAll("pictures") PicNumber pic, @ForAll("values") BigDecimal value) {
        for (CobolRounding r : new CobolRounding[] {CobolRounding.TRUNCATION, CobolRounding.NEAREST_AWAY_FROM_ZERO, CobolRounding.NEAREST_EVEN,
                CobolRounding.TOWARD_GREATER, CobolRounding.TOWARD_LESSER}) {
            Money stored = pic.store(value, r);
            assertThat(pic.fits(stored.amount())).isTrue();
            assertThat(stored.amount().scale()).isEqualTo(pic.scale());
        }
    }

    @Property
    void zonedAndPackedRoundTripEveryValueOfThePicture(@ForAll("fittingValues") PicAndValue pv) {
        for (ZonedDecimal.Convention c : ZonedDecimal.Convention.values()) {
            for (ZonedDecimal.SignPosition p : ZonedDecimal.SignPosition.values()) {
                byte[] bytes = ZonedDecimal.encode(pv.value(), pv.pic(), c, p);
                assertThat(ZonedDecimal.decode(bytes, pv.pic(), c, p)).isEqualByComparingTo(pv.value());
            }
        }
        assertThat(PackedDecimal.decode(PackedDecimal.encode(pv.value(), pv.pic()), pv.pic())).isEqualByComparingTo(pv.value());
        if (pv.pic().digits() <= 18) {
            assertThat(BinaryNumber.decode(BinaryNumber.encode(pv.value(), pv.pic()), pv.pic())).isEqualByComparingTo(pv.value());
        }
    }

    @Property
    void addingThenSubtractingIsIdentityWhenNothingOverflows(@ForAll("fittingValues") PicAndValue a) {
        PicNumber wide = PicNumber.signed(a.pic().integerDigits() + 2, a.pic().scale());
        Money x = wide.store(a.value(), CobolRounding.TRUNCATION);
        Money y = wide.store(a.value().negate(), CobolRounding.TRUNCATION);
        assertThat(x.add(y, CobolRounding.TRUNCATION).subtract(y, CobolRounding.TRUNCATION)).isEqualTo(x);
    }

    record PicAndValue(PicNumber pic, BigDecimal value) {
    }

    @Provide
    Arbitrary<BigDecimal> values() {
        return Arbitraries.bigDecimals().between(new BigDecimal("-1e12"), new BigDecimal("1e12")).ofScale(6);
    }

    @Provide
    Arbitrary<PicNumber> pictures() {
        return Combinators.combine(Arbitraries.integers().between(1, 13), Arbitraries.integers().between(0, 5), Arbitraries.of(true, false))
                .as(PicNumber::new);
    }

    @Provide
    Arbitrary<PicAndValue> fittingValues() {
        return pictures().flatMap(pic -> {
            BigInteger limit = BigInteger.TEN.pow(pic.digits()).subtract(BigInteger.ONE);
            BigInteger low = pic.signed() ? limit.negate() : BigInteger.ZERO;
            return Arbitraries.bigIntegers().between(low, limit).map(u -> new PicAndValue(pic, new BigDecimal(u, pic.scale())));
        });
    }
}

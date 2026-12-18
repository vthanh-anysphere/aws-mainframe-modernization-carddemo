package com.carddemo.modernization.platform.cobol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class EncodingTest {

    private static final PicNumber S3V2 = PicNumber.of("S9(3)V99");

    @Test
    void zonedEbcdicCarriesTheSignInTheLastZone() {
        byte[] neg = ZonedDecimal.encode(new BigDecimal("-123.45"), S3V2, ZonedDecimal.Convention.EBCDIC, ZonedDecimal.SignPosition.TRAILING);
        assertThat(neg).containsExactly(0xF1, 0xF2, 0xF3, 0xF4, 0xD5);
        byte[] pos = ZonedDecimal.encode(new BigDecimal("123.45"), S3V2, ZonedDecimal.Convention.EBCDIC, ZonedDecimal.SignPosition.TRAILING);
        assertThat(pos).containsExactly(0xF1, 0xF2, 0xF3, 0xF4, 0xC5);
        assertThat(ZonedDecimal.decode(neg, S3V2, ZonedDecimal.Convention.EBCDIC, ZonedDecimal.SignPosition.TRAILING)).isEqualByComparingTo("-123.45");
    }

    @Test
    void zonedAsciiConventionsDiffer() {
        byte[] overpunch = ZonedDecimal.encode(new BigDecimal("-123.45"), S3V2, ZonedDecimal.Convention.ASCII_OVERPUNCH, ZonedDecimal.SignPosition.TRAILING);
        assertThat(new String(overpunch, StandardCharsets.US_ASCII)).isEqualTo("1234N");
        byte[] zone7 = ZonedDecimal.encode(new BigDecimal("-123.45"), S3V2, ZonedDecimal.Convention.ASCII_ZONE_7, ZonedDecimal.SignPosition.TRAILING);
        assertThat(new String(zone7, StandardCharsets.US_ASCII)).isEqualTo("1234u");
        assertThat(ZonedDecimal.decode("1234{".getBytes(StandardCharsets.US_ASCII), S3V2, ZonedDecimal.Convention.ASCII_OVERPUNCH,
                ZonedDecimal.SignPosition.TRAILING)).isEqualByComparingTo("123.40");
        byte[] separate = ZonedDecimal.encode(new BigDecimal("-1.00"), S3V2, ZonedDecimal.Convention.ASCII_OVERPUNCH, ZonedDecimal.SignPosition.LEADING_SEPARATE);
        assertThat(new String(separate, StandardCharsets.US_ASCII)).isEqualTo("-00100");
    }

    @Test
    void badZonedOrPackedDataIsADataExceptionNotZero() {
        assertThatThrownBy(() -> ZonedDecimal.decode("12 45".getBytes(StandardCharsets.US_ASCII), S3V2, ZonedDecimal.Convention.ASCII_OVERPUNCH,
                ZonedDecimal.SignPosition.TRAILING)).isInstanceOf(InvalidNumericDataException.class);
        assertThatThrownBy(() -> PackedDecimal.decode(new byte[] {0x1A, 0x34, 0x5C}, S3V2))
                .isInstanceOf(InvalidNumericDataException.class);
    }

    @Test
    void packedDecimalPacksTwoDigitsPerByte() {
        byte[] packed = PackedDecimal.encode(new BigDecimal("-123.45"), S3V2);
        assertThat(packed).containsExactly(0x12, 0x34, 0x5D);
        assertThat(PackedDecimal.encode(new BigDecimal("12.34"), PicNumber.of("9(2)V99"))).containsExactly(0x01, 0x23, 0x4F);
        assertThat(PackedDecimal.decode(packed, S3V2)).isEqualByComparingTo("-123.45");
    }

    @Test
    void binaryIsBigEndianTwosComplement() {
        PicNumber s4 = PicNumber.of("S9(4)");
        assertThat(BinaryNumber.encode(new BigDecimal("-2"), s4)).containsExactly(0xFF, 0xFE);
        assertThat(BinaryNumber.decode(new byte[] {(byte) 0xFF, (byte) 0xFE}, s4)).isEqualByComparingTo("-2");
        assertThat(BinaryNumber.byteLength(PicNumber.of("9(9)"))).isEqualTo(4);
    }

    @Test
    void ebcdicCollationPutsLowerCaseBeforeUpperCaseBeforeDigits() {
        List<String> keys = new ArrayList<>(List.of("1A", "ab", "AB"));
        keys.sort(Ebcdic.collation(Ebcdic.CP037));
        assertThat(keys).containsExactly("ab", "AB", "1A");
        assertThat(Ebcdic.decode(Ebcdic.encode("HELLO 123", Ebcdic.CP1047), Ebcdic.CP1047)).isEqualTo("HELLO 123");
    }
}

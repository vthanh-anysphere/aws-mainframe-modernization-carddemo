package com.carddemo.modernization.platform.cobol;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * USAGE DISPLAY numerics ({@code PIC S9(5)V99}): one byte per digit, the sign carried in the zone of the first or
 * last digit, or in a separate byte. The byte values depend on where the file was written, so the convention is
 * explicit and chosen per file from the phase 4 data mapping.
 */
public final class ZonedDecimal {

    /** Which bytes represent digits and embedded signs. */
    public enum Convention {
        /** Mainframe bytes: digits X'F0'-X'F9'; sign zone C (or A, E, F) positive, D (or B) negative. */
        EBCDIC,
        /**
         * An EBCDIC file translated to ASCII as text: the signed digit shows as '{', 'A'-'I' (positive)
         * or '}', 'J'-'R' (negative); unsigned digits are '0'-'9'.
         */
        ASCII_OVERPUNCH,
        /** ASCII-based compilers (GnuCOBOL, Micro Focus defaults): positive '0'-'9', negative 'p'-'y' (X'70'-X'79'). */
        ASCII_ZONE_7
    }

    /** Where the sign is ({@code SIGN IS LEADING/TRAILING [SEPARATE CHARACTER]}); TRAILING is the COBOL default. */
    public enum SignPosition { TRAILING, LEADING, TRAILING_SEPARATE, LEADING_SEPARATE }

    private static final String OVERPUNCH_POSITIVE = "{ABCDEFGHI";
    private static final String OVERPUNCH_NEGATIVE = "}JKLMNOPQR";

    private ZonedDecimal() {
    }

    public static int byteLength(PicNumber pic, SignPosition position) {
        boolean separate = pic.signed() && (position == SignPosition.TRAILING_SEPARATE || position == SignPosition.LEADING_SEPARATE);
        return pic.digits() + (separate ? 1 : 0);
    }

    public static BigDecimal decode(byte[] field, PicNumber pic, Convention convention, SignPosition position) {
        if (field.length != byteLength(pic, position)) {
            throw new IllegalArgumentException("zoned field of " + pic + " is " + byteLength(pic, position) + " bytes, got " + field.length);
        }
        int start = 0;
        int end = field.length;
        boolean negative = false;
        if (pic.signed() && position == SignPosition.LEADING_SEPARATE) {
            negative = separateSign(field[0], convention);
            start = 1;
        } else if (pic.signed() && position == SignPosition.TRAILING_SEPARATE) {
            negative = separateSign(field[end - 1], convention);
            end -= 1;
        }
        int signIndex = !pic.signed() || position == SignPosition.TRAILING_SEPARATE || position == SignPosition.LEADING_SEPARATE
                ? -1 : (position == SignPosition.LEADING ? start : end - 1);
        StringBuilder digits = new StringBuilder(pic.digits());
        for (int i = start; i < end; i++) {
            int b = field[i] & 0xFF;
            if (i == signIndex) {
                int[] signed = signedDigit(b, convention);
                digits.append((char) ('0' + signed[0]));
                negative = signed[1] < 0;
            } else {
                digits.append((char) ('0' + plainDigit(b, convention)));
            }
        }
        BigInteger unscaled = new BigInteger(digits.toString());
        return new BigDecimal(negative ? unscaled.negate() : unscaled, pic.scale());
    }

    /** Encodes a value that already fits the picture (store it with {@link PicNumber#store} first). */
    public static byte[] encode(BigDecimal value, PicNumber pic, Convention convention, SignPosition position) {
        if (!pic.fits(value)) {
            throw new IllegalArgumentException(value.toPlainString() + " does not fit " + pic + "; store it with PicNumber.store first");
        }
        String digits = value.setScale(pic.scale()).unscaledValue().abs().toString();
        digits = "0".repeat(pic.digits() - digits.length()) + digits;
        boolean negative = value.signum() < 0;
        byte[] out = new byte[byteLength(pic, position)];
        int offset = pic.signed() && position == SignPosition.LEADING_SEPARATE ? 1 : 0;
        for (int i = 0; i < digits.length(); i++) {
            out[offset + i] = plainByte(digits.charAt(i) - '0', convention);
        }
        if (!pic.signed()) {
            return out;
        }
        switch (position) {
            case LEADING_SEPARATE -> out[0] = separateByte(negative, convention);
            case TRAILING_SEPARATE -> out[out.length - 1] = separateByte(negative, convention);
            case LEADING -> out[0] = signedByte(digits.charAt(0) - '0', negative, convention);
            case TRAILING -> out[out.length - 1] = signedByte(digits.charAt(digits.length() - 1) - '0', negative, convention);
            default -> throw new IllegalStateException(position.name());
        }
        return out;
    }

    private static int plainDigit(int b, Convention convention) {
        int digit = convention == Convention.EBCDIC ? b - 0xF0 : b - '0';
        if (digit < 0 || digit > 9) {
            throw new InvalidNumericDataException(String.format("byte X'%02X' is not a %s digit", b, convention));
        }
        return digit;
    }

    private static int[] signedDigit(int b, Convention convention) {
        switch (convention) {
            case EBCDIC -> {
                int zone = b >> 4;
                int digit = b & 0x0F;
                if (digit <= 9 && (zone == 0xC || zone == 0xF || zone == 0xA || zone == 0xE)) {
                    return new int[] {digit, 1};
                }
                if (digit <= 9 && (zone == 0xD || zone == 0xB)) {
                    return new int[] {digit, -1};
                }
            }
            case ASCII_OVERPUNCH -> {
                int pos = OVERPUNCH_POSITIVE.indexOf(b);
                int neg = OVERPUNCH_NEGATIVE.indexOf(b);
                if (pos >= 0) {
                    return new int[] {pos, 1};
                }
                if (neg >= 0) {
                    return new int[] {neg, -1};
                }
                if (b >= '0' && b <= '9') {
                    return new int[] {b - '0', 1};
                }
            }
            case ASCII_ZONE_7 -> {
                if (b >= '0' && b <= '9') {
                    return new int[] {b - '0', 1};
                }
                if (b >= 0x70 && b <= 0x79) {
                    return new int[] {b - 0x70, -1};
                }
            }
            default -> throw new IllegalStateException(convention.name());
        }
        throw new InvalidNumericDataException(String.format("byte X'%02X' is not a signed %s digit", b, convention));
    }

    private static byte plainByte(int digit, Convention convention) {
        return (byte) (convention == Convention.EBCDIC ? 0xF0 + digit : '0' + digit);
    }

    private static byte signedByte(int digit, boolean negative, Convention convention) {
        return switch (convention) {
            case EBCDIC -> (byte) ((negative ? 0xD0 : 0xC0) + digit);
            case ASCII_OVERPUNCH -> (byte) (negative ? OVERPUNCH_NEGATIVE : OVERPUNCH_POSITIVE).charAt(digit);
            case ASCII_ZONE_7 -> (byte) (negative ? 0x70 + digit : '0' + digit);
        };
    }

    private static boolean separateSign(byte b, Convention convention) {
        int v = b & 0xFF;
        int plus = convention == Convention.EBCDIC ? 0x4E : '+';
        int minus = convention == Convention.EBCDIC ? 0x60 : '-';
        if (v != plus && v != minus) {
            throw new InvalidNumericDataException(String.format("byte X'%02X' is not a separate sign", v));
        }
        return v == minus;
    }

    private static byte separateByte(boolean negative, Convention convention) {
        if (convention == Convention.EBCDIC) {
            return (byte) (negative ? 0x60 : 0x4E);
        }
        return (byte) (negative ? '-' : '+');
    }
}

package com.carddemo.modernization.platform.cobol;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * COMP-3 (packed decimal): two digits per byte, the last nibble is the sign. A picture of n digits takes
 * n / 2 + 1 bytes; with an even n the first nibble is a pad zero. Signed fields write C or D, unsigned write F.
 */
public final class PackedDecimal {

    private PackedDecimal() {
    }

    public static int byteLength(PicNumber pic) {
        return pic.digits() / 2 + 1;
    }

    public static BigDecimal decode(byte[] field, PicNumber pic) {
        if (field.length != byteLength(pic)) {
            throw new IllegalArgumentException("packed field of " + pic + " is " + byteLength(pic) + " bytes, got " + field.length);
        }
        StringBuilder digits = new StringBuilder(field.length * 2);
        for (int i = 0; i < field.length; i++) {
            int b = field[i] & 0xFF;
            digits.append(nibble(b >> 4, i, field));
            if (i < field.length - 1) {
                digits.append(nibble(b & 0x0F, i, field));
            }
        }
        int sign = field[field.length - 1] & 0x0F;
        boolean negative = switch (sign) {
            case 0xD, 0xB -> true;
            case 0xC, 0xF, 0xA, 0xE -> false;
            default -> throw new InvalidNumericDataException(String.format("sign nibble X'%X' in packed field of %s", sign, pic));
        };
        BigInteger unscaled = new BigInteger(digits.toString());
        return new BigDecimal(negative ? unscaled.negate() : unscaled, pic.scale());
    }

    /** Encodes a value that already fits the picture (store it with {@link PicNumber#store} first). */
    public static byte[] encode(BigDecimal value, PicNumber pic) {
        if (!pic.fits(value)) {
            throw new IllegalArgumentException(value.toPlainString() + " does not fit " + pic + "; store it with PicNumber.store first");
        }
        int length = byteLength(pic);
        String digits = value.setScale(pic.scale()).unscaledValue().abs().toString();
        digits = "0".repeat(length * 2 - 1 - digits.length()) + digits;
        int sign = !pic.signed() ? 0xF : value.signum() < 0 ? 0xD : 0xC;
        byte[] out = new byte[length];
        for (int i = 0; i < length; i++) {
            int high = digits.charAt(2 * i) - '0';
            int low = i == length - 1 ? sign : digits.charAt(2 * i + 1) - '0';
            out[i] = (byte) ((high << 4) | low);
        }
        return out;
    }

    private static char nibble(int n, int index, byte[] field) {
        if (n > 9) {
            throw new InvalidNumericDataException(String.format("digit nibble X'%X' at byte %d of a packed field", n, index));
        }
        return (char) ('0' + n);
    }
}

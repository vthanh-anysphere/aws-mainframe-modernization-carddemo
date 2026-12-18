package com.carddemo.modernization.platform.cobol;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * COMP, COMP-4, BINARY and COMP-5: big-endian two's complement in 2, 4 or 8 bytes (1-4, 5-9 and 10-18 digits).
 * Whether a stored value is cut to the PIC digits (COMP with TRUNC(STD)) or to the bytes (COMP-5, TRUNC(BIN))
 * is a compiler option, so callers fit the value with {@link PicNumber#store} or keep the full binary range
 * as the legacy build did.
 */
public final class BinaryNumber {

    private BinaryNumber() {
    }

    public static int byteLength(PicNumber pic) {
        int digits = pic.digits();
        if (digits <= 4) {
            return 2;
        }
        if (digits <= 9) {
            return 4;
        }
        if (digits <= 18) {
            return 8;
        }
        throw new IllegalArgumentException("binary fields hold at most 18 digits: " + pic);
    }

    public static BigDecimal decode(byte[] field, PicNumber pic) {
        if (field.length != byteLength(pic)) {
            throw new IllegalArgumentException("binary field of " + pic + " is " + byteLength(pic) + " bytes, got " + field.length);
        }
        BigInteger raw = pic.signed() ? new BigInteger(field) : new BigInteger(1, field);
        return new BigDecimal(raw, pic.scale());
    }

    public static byte[] encode(BigDecimal value, PicNumber pic) {
        int length = byteLength(pic);
        BigInteger raw = value.setScale(pic.scale()).unscaledValue();
        if (!pic.signed() && raw.signum() < 0) {
            throw new IllegalArgumentException("negative value for unsigned binary field " + pic);
        }
        byte[] twos = raw.toByteArray();
        int bits = pic.signed() ? raw.bitLength() + 1 : raw.bitLength();
        if (bits > length * 8) {
            throw new IllegalArgumentException(value.toPlainString() + " does not fit " + length + " bytes");
        }
        byte[] out = new byte[length];
        byte pad = (byte) (raw.signum() < 0 ? 0xFF : 0x00);
        for (int i = 0; i < length; i++) {
            int src = twos.length - length + i;
            out[i] = src >= 0 ? twos[src] : pad;
        }
        return out;
    }
}

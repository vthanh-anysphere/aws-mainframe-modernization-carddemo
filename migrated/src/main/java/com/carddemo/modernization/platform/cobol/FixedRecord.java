package com.carddemo.modernization.platform.cobol;

import java.math.BigDecimal;
import java.util.Arrays;

/**
 * One immutable fixed-width record. Reads decode a field from its bytes; writes return a new record with the field
 * set the way a COBOL MOVE sets it: alphanumeric values are left-justified, space-filled and cut on the right,
 * numeric values must already fit the field's picture (use {@link PicNumber#store} with the statement's rounding).
 */
public final class FixedRecord {

    private final RecordLayout layout;
    private final byte[] bytes;

    FixedRecord(RecordLayout layout, byte[] bytes) {
        this.layout = layout;
        this.bytes = bytes;
    }

    public RecordLayout layout() {
        return layout;
    }

    public byte[] toBytes() {
        return bytes.clone();
    }

    /** The field's text exactly as stored, trailing spaces included. */
    public String text(String field) {
        RecordLayout.Field f = layout.require(field);
        return new String(bytes, f.offset(), f.length(), layout.charset());
    }

    public BigDecimal number(String field) {
        RecordLayout.Field f = layout.require(field);
        byte[] raw = Arrays.copyOfRange(bytes, f.offset(), f.offset() + f.length());
        return switch (f.usage()) {
            case DISPLAY -> ZonedDecimal.decode(raw, f.pic(), layout.zonedConvention(), f.sign());
            case PACKED -> PackedDecimal.decode(raw, f.pic());
            case BINARY -> BinaryNumber.decode(raw, f.pic());
            case ALPHANUMERIC -> throw new IllegalArgumentException(field + " is alphanumeric; use text()");
        };
    }

    public Money money(String field) {
        return new Money(number(field), layout.require(field).pic());
    }

    public FixedRecord withText(String field, String value) {
        RecordLayout.Field f = layout.require(field);
        if (f.usage() != RecordLayout.Usage.ALPHANUMERIC) {
            throw new IllegalArgumentException(field + " is numeric; use withNumber()");
        }
        byte[] encoded = value.getBytes(layout.charset());
        byte[] target = new byte[f.length()];
        Arrays.fill(target, " ".getBytes(layout.charset())[0]);
        System.arraycopy(encoded, 0, target, 0, Math.min(encoded.length, target.length));
        return with(f, target);
    }

    public FixedRecord withNumber(String field, BigDecimal value) {
        RecordLayout.Field f = layout.require(field);
        byte[] encoded = switch (f.usage()) {
            case DISPLAY -> ZonedDecimal.encode(value, f.pic(), layout.zonedConvention(), f.sign());
            case PACKED -> PackedDecimal.encode(value, f.pic());
            case BINARY -> BinaryNumber.encode(value, f.pic());
            case ALPHANUMERIC -> throw new IllegalArgumentException(field + " is alphanumeric; use withText()");
        };
        return with(f, encoded);
    }

    public FixedRecord withMoney(String field, Money value) {
        return withNumber(field, value.amount());
    }

    private FixedRecord with(RecordLayout.Field f, byte[] fieldBytes) {
        byte[] copy = bytes.clone();
        System.arraycopy(fieldBytes, 0, copy, f.offset(), f.length());
        return new FixedRecord(layout, copy);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FixedRecord other && other.layout == layout && Arrays.equals(other.bytes, bytes);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(bytes);
    }
}

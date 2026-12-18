package com.example.carddemo.poc.typelist.domain;

/**
 * One output field of CTRTLIAO: the O value, the A (attribute) and C (colour) bytes, and whether the program moved
 * -1 to its L field, which with SEND MAP ... CURSOR places the cursor on the first such field.
 */
public record ScreenField(String value, FieldAttribute attribute, FieldColor color, boolean cursor) {

    public ScreenField withValue(String v) {
        return new ScreenField(v, attribute, color, cursor);
    }

    public ScreenField withAttribute(FieldAttribute a) {
        return new ScreenField(value, a, color, cursor);
    }

    public ScreenField withColor(FieldColor c) {
        return new ScreenField(value, attribute, c, cursor);
    }

    public ScreenField withCursor() {
        return new ScreenField(value, attribute, color, true);
    }
}

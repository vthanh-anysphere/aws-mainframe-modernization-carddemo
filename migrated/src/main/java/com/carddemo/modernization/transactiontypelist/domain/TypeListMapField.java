package com.carddemo.modernization.transactiontypelist.domain;

/**
 * One output field of map CTRTLIA: its data (…O, LOW-VALUES when not sent), attribute (…A), colour (…C) and
 * whether the program asked for the cursor there (MOVE -1 TO …L).
 */
public record TypeListMapField(String value, TypeListAttribute attribute, TypeListColor color, boolean cursor) {

    public static TypeListMapField untouched(int length) {
        return new TypeListMapField(TypeListText.lowValues(length), TypeListAttribute.MAP_DEFAULT, TypeListColor.MAP_DEFAULT, false);
    }

    public TypeListMapField withValue(String v) {
        return new TypeListMapField(v, attribute, color, cursor);
    }

    public TypeListMapField withAttribute(TypeListAttribute a) {
        return new TypeListMapField(value, a, color, cursor);
    }

    public TypeListMapField withColor(TypeListColor c) {
        return new TypeListMapField(value, attribute, c, cursor);
    }

    public TypeListMapField withCursor() {
        return new TypeListMapField(value, attribute, color, true);
    }
}

package com.carddemo.modernization.platform.cobol;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A fixed-width record described by its copybook: the byte offset, length and usage of every elementary item.
 * Offsets and pictures come from the phase 4 field mapping ({@code modernization/data/*.mapping.json}), never from
 * sample data. Fields may not overlap: each REDEFINES variant is its own layout over the same bytes, chosen by the
 * discriminator the legacy program tests.
 */
public final class RecordLayout {

    public enum Usage { ALPHANUMERIC, DISPLAY, PACKED, BINARY }

    public record Field(String name, int offset, int length, Usage usage, PicNumber pic, ZonedDecimal.SignPosition sign) {
    }

    private final String name;
    private final int length;
    private final Charset charset;
    private final ZonedDecimal.Convention zoned;
    private final Map<String, Field> fields;

    private RecordLayout(Builder b) {
        this.name = b.name;
        this.length = b.length;
        this.charset = b.charset;
        this.zoned = b.zoned;
        List<Field> sorted = new ArrayList<>(b.fields);
        sorted.sort(Comparator.comparingInt(Field::offset));
        int end = 0;
        String previous = "start of record";
        Map<String, Field> byName = new LinkedHashMap<>();
        for (Field f : sorted) {
            if (f.offset() < end) {
                throw new IllegalArgumentException(name + ": " + f.name() + " overlaps " + previous + "; model a REDEFINES as its own layout");
            }
            if (f.offset() + f.length() > length) {
                throw new IllegalArgumentException(name + ": " + f.name() + " ends at byte " + (f.offset() + f.length()) + " of a " + length + "-byte record");
            }
            if (byName.putIfAbsent(f.name(), f) != null) {
                throw new IllegalArgumentException(name + ": duplicate field " + f.name());
            }
            end = f.offset() + f.length();
            previous = f.name();
        }
        this.fields = byName;
    }

    public static Builder builder(String name, int length, Charset charset, ZonedDecimal.Convention zoned) {
        return new Builder(name, length, charset, zoned);
    }

    public String name() {
        return name;
    }

    public int length() {
        return length;
    }

    public Charset charset() {
        return charset;
    }

    public ZonedDecimal.Convention zonedConvention() {
        return zoned;
    }

    public List<Field> fields() {
        return List.copyOf(fields.values());
    }

    public Optional<Field> field(String fieldName) {
        return Optional.ofNullable(fields.get(fieldName));
    }

    Field require(String fieldName) {
        return field(fieldName).orElseThrow(() -> new IllegalArgumentException(name + " has no field " + fieldName));
    }

    /** Parses one record; the byte count must equal the record length. */
    public FixedRecord read(byte[] bytes) {
        if (bytes.length != length) {
            throw new IllegalArgumentException(name + " records are " + length + " bytes, got " + bytes.length);
        }
        return new FixedRecord(this, bytes.clone());
    }

    /** A record as INITIALIZE leaves it: spaces in alphanumeric items and FILLER, zero in numeric items. */
    public FixedRecord blank() {
        byte[] bytes = new byte[length];
        byte space = " ".getBytes(charset)[0];
        Arrays.fill(bytes, space);
        FixedRecord r = new FixedRecord(this, bytes);
        for (Field f : fields.values()) {
            if (f.usage() != Usage.ALPHANUMERIC) {
                r = r.withNumber(f.name(), BigDecimal.ZERO.setScale(f.pic().scale()));
            }
        }
        return r;
    }

    public static final class Builder {
        private final String name;
        private final int length;
        private final Charset charset;
        private final ZonedDecimal.Convention zoned;
        private final List<Field> fields = new ArrayList<>();

        private Builder(String name, int length, Charset charset, ZonedDecimal.Convention zoned) {
            this.name = name;
            this.length = length;
            this.charset = charset;
            this.zoned = zoned;
        }

        /** {@code PIC X(n)}. */
        public Builder alphanumeric(String field, int offset, int bytes) {
            fields.add(new Field(field, offset, bytes, Usage.ALPHANUMERIC, null, null));
            return this;
        }

        /** USAGE DISPLAY numeric with the sign in the last digit (the COBOL default). */
        public Builder display(String field, int offset, String picture) {
            return display(field, offset, picture, ZonedDecimal.SignPosition.TRAILING);
        }

        public Builder display(String field, int offset, String picture, ZonedDecimal.SignPosition sign) {
            PicNumber pic = PicNumber.of(picture);
            fields.add(new Field(field, offset, ZonedDecimal.byteLength(pic, sign), Usage.DISPLAY, pic, sign));
            return this;
        }

        /** COMP-3. */
        public Builder packed(String field, int offset, String picture) {
            PicNumber pic = PicNumber.of(picture);
            fields.add(new Field(field, offset, PackedDecimal.byteLength(pic), Usage.PACKED, pic, null));
            return this;
        }

        /** COMP, COMP-4, BINARY, COMP-5. */
        public Builder binary(String field, int offset, String picture) {
            PicNumber pic = PicNumber.of(picture);
            fields.add(new Field(field, offset, BinaryNumber.byteLength(pic), Usage.BINARY, pic, null));
            return this;
        }

        public RecordLayout build() {
            return new RecordLayout(this);
        }
    }
}

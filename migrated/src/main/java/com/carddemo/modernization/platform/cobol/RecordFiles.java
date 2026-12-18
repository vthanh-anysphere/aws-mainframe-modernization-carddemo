package com.carddemo.modernization.platform.cobol;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Sequential file I/O with the legacy file organisation made explicit. Fixed (RECORDING MODE F) files hold records
 * back to back with no separators. LINE SEQUENTIAL files end every record with a newline, and whether trailing
 * spaces are written depends on the legacy runtime, so the writer takes that as a parameter.
 */
public final class RecordFiles {

    public enum TrailingSpaces { KEEP, TRIM }

    private RecordFiles() {
    }

    public static List<FixedRecord> readFixed(Path file, RecordLayout layout) {
        byte[] all = read(file);
        if (all.length % layout.length() != 0) {
            throw new IllegalArgumentException(file + " is " + all.length + " bytes, not a multiple of the " + layout.length() + "-byte " + layout.name() + " record");
        }
        List<FixedRecord> out = new ArrayList<>(all.length / layout.length());
        for (int i = 0; i < all.length; i += layout.length()) {
            out.add(layout.read(Arrays.copyOfRange(all, i, i + layout.length())));
        }
        return out;
    }

    /** LINE SEQUENTIAL input: a short line is padded with spaces to the record length, as the COBOL runtime does. */
    public static List<FixedRecord> readLines(Path file, RecordLayout layout) {
        String text = new String(read(file), layout.charset());
        List<FixedRecord> out = new ArrayList<>();
        for (String line : text.split("\n", -1)) {
            if (line.isEmpty()) {
                continue;
            }
            String padded = line.length() >= layout.length() ? line.substring(0, layout.length()) : line + " ".repeat(layout.length() - line.length());
            out.add(layout.read(padded.getBytes(layout.charset())));
        }
        return out;
    }

    public static void writeFixed(Path file, List<FixedRecord> records) {
        int size = records.stream().mapToInt(r -> r.layout().length()).sum();
        byte[] all = new byte[size];
        int at = 0;
        for (FixedRecord r : records) {
            byte[] b = r.toBytes();
            System.arraycopy(b, 0, all, at, b.length);
            at += b.length;
        }
        write(file, all);
    }

    public static void writeLines(Path file, List<String> lines, Charset charset, TrailingSpaces trailing) {
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            sb.append(trailing == TrailingSpaces.TRIM ? line.stripTrailing() : line).append('\n');
        }
        write(file, sb.toString().getBytes(charset));
    }

    private static byte[] read(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
    }

    private static void write(Path file, byte[] bytes) {
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(file, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write " + file, e);
        }
    }
}

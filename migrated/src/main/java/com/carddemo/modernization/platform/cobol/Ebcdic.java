package com.carddemo.modernization.platform.cobol;

import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.Comparator;

/**
 * EBCDIC text and collation. Mainframe SORT, SEARCH ALL, indexed-file key order and IF comparisons of
 * alphanumeric fields all follow the EBCDIC byte order: lower case before upper case, letters before digits.
 * Java's String order is the reverse, so any order that reaches an output goes through {@link #collation}.
 */
public final class Ebcdic {

    /** US/Canada code page, the most common default for COBOL data. */
    public static final Charset CP037 = Charset.forName("IBM037");
    /** Latin-1 open systems code page used by z/OS UNIX and many Db2 subsystems. */
    public static final Charset CP1047 = Charset.forName("IBM1047");

    private Ebcdic() {
    }

    public static String decode(byte[] bytes, Charset codePage) {
        return new String(bytes, codePage);
    }

    public static byte[] encode(String text, Charset codePage) {
        return text.getBytes(codePage);
    }

    /** Orders strings as the mainframe would: by their unsigned bytes in the given code page. */
    public static Comparator<String> collation(Charset codePage) {
        return (a, b) -> Arrays.compareUnsigned(a.getBytes(codePage), b.getBytes(codePage));
    }
}

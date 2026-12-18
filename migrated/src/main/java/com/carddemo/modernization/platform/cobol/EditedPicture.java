package com.carddemo.modernization.platform.cobol;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A numeric-edited PICTURE ({@code ZZZ,ZZ9.99-}, {@code $$$,$$9.99CR}, {@code ***,**9.99}, {@code 99/99/99}) and
 * the MOVE into it: the value is truncated (never rounded) to the picture's decimals and its high-order digits.
 *
 * <p>Supported symbols: {@code 9 Z * . , B 0 /}, a fixed leading or trailing {@code +} or {@code -}, trailing
 * {@code CR}/{@code DB}, a fixed or floating {@code $}, and a floating {@code +} or {@code -} string. Anything else
 * (P, V, S, E, other currency signs, DECIMAL-POINT IS COMMA) is rejected rather than guessed.
 */
public final class EditedPicture {

    private enum Kind { NINE, ZERO_SUPPRESS, STAR, FLOAT_SYMBOL, FLOAT_DIGIT, POINT, INSERT, LEADING_SIGN, CURRENCY, TRAILING_SIGN }

    private record Slot(Kind kind, String symbol) {
        boolean isDigit() {
            return kind == Kind.NINE || kind == Kind.ZERO_SUPPRESS || kind == Kind.STAR || kind == Kind.FLOAT_DIGIT;
        }
    }

    private static final Pattern REPEAT = Pattern.compile("(.)\\((\\d+)\\)");
    private static final String INSERTION = ",B0/";

    private final String picture;
    private final List<Slot> slots;
    private final int digits;
    private final int fractionDigits;
    private final boolean checkProtect;

    private EditedPicture(String picture, List<Slot> slots) {
        this.picture = picture;
        this.slots = List.copyOf(slots);
        int total = 0;
        int fraction = 0;
        boolean afterPoint = false;
        for (Slot s : slots) {
            if (s.kind() == Kind.POINT) {
                afterPoint = true;
            } else if (s.isDigit()) {
                total++;
                if (afterPoint) {
                    fraction++;
                }
            }
        }
        this.digits = total;
        this.fractionDigits = fraction;
        this.checkProtect = slots.stream().anyMatch(s -> s.kind() == Kind.STAR);
        if (checkProtect && slots.stream().anyMatch(s -> s.kind() == Kind.ZERO_SUPPRESS)) {
            throw new IllegalArgumentException("Z and * in one picture: " + picture);
        }
    }

    public static EditedPicture of(String picture) {
        String expanded = expand(picture.toUpperCase(Locale.ROOT));
        List<String> tokens = tokenize(expanded);
        List<Slot> slots = new ArrayList<>();
        int i = 0;
        if (i + 1 < tokens.size() && isSign(tokens.get(i)) && !tokens.get(i + 1).equals(tokens.get(i))) {
            slots.add(new Slot(Kind.LEADING_SIGN, tokens.get(i++)));
        }
        String floating = null;
        if (i < tokens.size() && (tokens.get(i).equals("$") || (slots.isEmpty() && isSign(tokens.get(i))))) {
            String f = tokens.get(i);
            int end = i;
            int count = 0;
            while (end < tokens.size() && (tokens.get(end).equals(f) || INSERTION.contains(tokens.get(end)))) {
                count += tokens.get(end).equals(f) ? 1 : 0;
                end++;
            }
            if (count >= 2) {
                floating = f;
                boolean first = true;
                for (; i < end; i++) {
                    String t = tokens.get(i);
                    if (t.equals(f)) {
                        slots.add(new Slot(first ? Kind.FLOAT_SYMBOL : Kind.FLOAT_DIGIT, f));
                        first = false;
                    } else {
                        slots.add(new Slot(Kind.INSERT, t));
                    }
                }
            } else if (f.equals("$")) {
                slots.add(new Slot(Kind.CURRENCY, f));
                i++;
            }
        }
        for (; i < tokens.size(); i++) {
            String t = tokens.get(i);
            boolean last = i == tokens.size() - 1;
            switch (t) {
                case "9" -> slots.add(new Slot(Kind.NINE, t));
                case "Z" -> slots.add(new Slot(Kind.ZERO_SUPPRESS, t));
                case "*" -> slots.add(new Slot(Kind.STAR, t));
                case "." -> slots.add(new Slot(Kind.POINT, t));
                case ",", "B", "0", "/" -> slots.add(new Slot(Kind.INSERT, t));
                case "CR", "DB", "+", "-" -> {
                    if (!last) {
                        throw new IllegalArgumentException("sign " + t + " must end the picture: " + picture);
                    }
                    slots.add(new Slot(Kind.TRAILING_SIGN, t));
                }
                default -> throw new IllegalArgumentException("unsupported symbol " + t + " in edited picture " + picture
                        + (floating != null ? " (floating " + floating + ")" : ""));
            }
        }
        if (slots.stream().noneMatch(Slot::isDigit)) {
            throw new IllegalArgumentException("no digit positions in " + picture);
        }
        return new EditedPicture(picture, slots);
    }

    public int length() {
        return slots.stream().mapToInt(s -> s.symbol().length()).sum();
    }

    public String format(Money value) {
        return format(value.amount());
    }

    public String format(BigDecimal value) {
        BigDecimal v = value.setScale(fractionDigits, RoundingMode.DOWN);
        boolean negative = v.signum() < 0;
        String all = v.unscaledValue().abs().toString();
        String d = all.length() >= digits ? all.substring(all.length() - digits) : "0".repeat(digits - all.length()) + all;
        boolean allZero = d.chars().allMatch(c -> c == '0');
        boolean hasNine = slots.stream().anyMatch(s -> s.kind() == Kind.NINE);
        char fill = checkProtect ? '*' : ' ';
        StringBuilder out = new StringBuilder(length());
        if (allZero && !hasNine) {
            for (Slot s : slots) {
                char c = s.kind() == Kind.POINT && checkProtect ? '.' : fill;
                out.append(String.valueOf(c).repeat(s.symbol().length()));
            }
            return out.toString();
        }
        int significant = significantFrom(d);
        int floatAt = -1;
        for (int i = 0; i < significant; i++) {
            Kind k = slots.get(i).kind();
            if (k == Kind.FLOAT_SYMBOL || k == Kind.FLOAT_DIGIT) {
                floatAt = i;
            }
        }
        int next = 0;
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            boolean shown = i >= significant;
            switch (s.kind()) {
                case NINE, ZERO_SUPPRESS, STAR, FLOAT_DIGIT -> {
                    char digit = d.charAt(next++);
                    out.append(shown ? digit : s.kind() == Kind.STAR ? '*' : ' ');
                }
                case FLOAT_SYMBOL -> out.append(' ');
                case POINT -> out.append('.');
                case INSERT -> out.append(!shown ? fill : s.symbol().equals("B") ? ' ' : s.symbol().charAt(0));
                case CURRENCY -> out.append('$');
                case LEADING_SIGN, TRAILING_SIGN -> out.append(sign(s.symbol(), negative));
                default -> throw new IllegalStateException(s.kind().name());
            }
        }
        if (floatAt >= 0) {
            out.setCharAt(floatAt, sign(slots.get(floatAt).symbol(), negative).charAt(0));
        }
        return out.toString();
    }

    private int significantFrom(String d) {
        int next = 0;
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            if (s.kind() == Kind.NINE || s.kind() == Kind.POINT) {
                return i;
            }
            if (s.isDigit() && d.charAt(next++) != '0') {
                return i;
            }
        }
        return slots.size();
    }

    private static String sign(String symbol, boolean negative) {
        return switch (symbol) {
            case "$" -> "$";
            case "+" -> negative ? "-" : "+";
            case "-" -> negative ? "-" : " ";
            case "CR" -> negative ? "CR" : "  ";
            case "DB" -> negative ? "DB" : "  ";
            default -> throw new IllegalStateException(symbol);
        };
    }

    private static boolean isSign(String t) {
        return t.equals("+") || t.equals("-");
    }

    private static String expand(String pic) {
        Matcher m = REPEAT.matcher(pic);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1).repeat(Integer.parseInt(m.group(2)))));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static List<String> tokenize(String pic) {
        List<String> tokens = new ArrayList<>();
        int i = 0;
        while (i < pic.length()) {
            int width = pic.startsWith("CR", i) || pic.startsWith("DB", i) ? 2 : 1;
            tokens.add(pic.substring(i, i + width));
            i += width;
        }
        return tokens;
    }

    @Override
    public String toString() {
        return picture;
    }
}

package openmsme.dsr.domain;

import java.math.BigDecimal;

/**
 * Parses a number a person typed, accepting a comma only as a well-formed
 * thousands separator — Indian grouping (1,00,000) or international grouping
 * (100,000) — and refusing anything else, so that a stray comma can never be
 * read as a silent multiplier. "1,5", "80,50" (a decimal comma) and "1,00,00"
 * (a short last group) are all rejected, not quietly turned into 15 or 8050.
 *
 * <p>Every value the tool writes back into an input must read back through this
 * parser, so {@link Money#plain} and the UI pre-fills emit only forms it accepts.
 */
public final class Decimals {

    private Decimals() {
    }

    /** Parses a non-negative decimal. Throws {@link IllegalArgumentException} naming what was typed. */
    public static BigDecimal parse(String raw) {
        if (raw == null) {
            throw bad("", "nothing was typed");
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            throw bad(raw, "nothing was typed");
        }
        if (s.startsWith("+") || s.startsWith("-")) {
            throw bad(raw, "a value here cannot be negative or signed");
        }
        int dot = s.indexOf('.');
        if (s.indexOf('.', dot + 1) >= 0) {
            throw bad(raw, "more than one decimal point");
        }
        String intPart = dot < 0 ? s : s.substring(0, dot);
        String fracPart = dot < 0 ? "" : s.substring(dot + 1);
        if (!fracPart.isEmpty() && !fracPart.chars().allMatch(c -> c >= '0' && c <= '9')) {
            throw bad(raw, "the part after the decimal point must be digits only");
        }
        if (dot >= 0 && fracPart.isEmpty()) {
            throw bad(raw, "a decimal point with no digits after it");
        }
        String digits;
        if (intPart.isEmpty()) {
            digits = "0";
        } else if (intPart.indexOf(',') < 0) {
            if (!intPart.chars().allMatch(c -> c >= '0' && c <= '9')) {
                throw bad(raw, "it is not a number");
            }
            digits = intPart;
        } else if (intPart.matches("\\d{1,3}(,\\d{3})+") || intPart.matches("\\d{1,2}(,\\d{2})*,\\d{3}")) {
            // first alternative: international 1,000 / 100,000; second: Indian 1,00,000 / 12,34,567
            digits = intPart.replace(",", "");
        } else {
            throw bad(raw, "the commas are not a valid thousands grouping"
                    + " (use 1,00,000 or 100,000)");
        }
        String combined = fracPart.isEmpty() ? digits : digits + "." + fracPart;
        return new BigDecimal(combined);
    }

    /** Parses, then refuses more than {@code maxScale} digits after the decimal point. */
    public static BigDecimal scaled(String raw, int maxScale, String what) {
        BigDecimal v = parse(raw);
        if (v.scale() > maxScale) {
            throw new IllegalArgumentException("\"" + raw.trim() + "\" has more than " + maxScale
                    + (maxScale == 1 ? " digit" : " digits") + " after the decimal point for " + what);
        }
        return v.stripTrailingZeros().scale() < 0 ? v.setScale(0) : v;
    }

    private static IllegalArgumentException bad(String raw, String why) {
        return new IllegalArgumentException("\"" + raw + "\" is not a valid number: " + why);
    }
}

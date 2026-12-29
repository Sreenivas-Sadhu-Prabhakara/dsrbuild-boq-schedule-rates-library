package openmsme.dsr.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * All money is held as an integer number of <strong>paise</strong> (a long), so
 * there is never a binary-float rupee. A rate is entered in rupees and paise and
 * stored as paise; every product and percentage is computed in exact decimal and
 * rounded <strong>half-up</strong> to the nearest paisa. The rounding mode is the
 * one named here and nowhere else.
 */
public final class Money {

    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    private static final BigDecimal TEN_K = BigDecimal.valueOf(10000);

    private Money() {
    }

    /** Parses rupees (with optional 1,00,000 / 100,000 grouping) to paise; refuses more than two decimals. */
    public static long parsePaise(String raw, String what) {
        BigDecimal rupees = Decimals.scaled(raw, 2, what);
        try {
            return rupees.movePointRight(2).longValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("\"" + raw.trim() + "\" is too large for " + what);
        }
    }

    /** Multiplies a paise rate by a quantity and rounds half-up to whole paise. */
    public static long times(long paise, BigDecimal quantity) {
        return BigDecimal.valueOf(paise).multiply(quantity).setScale(0, ROUNDING).longValueExact();
    }

    /** Takes {@code basisPoints}/10000 of a paise amount, rounded half-up (1800 bp = 18%). */
    public static long percent(long paise, int basisPoints) {
        return BigDecimal.valueOf(paise).multiply(BigDecimal.valueOf(basisPoints))
                .divide(TEN_K, 0, ROUNDING).longValueExact();
    }

    /** Parses a percentage like "18" or "112.50" (max two decimals) to basis points. */
    public static int parseBasisPoints(String raw, String what) {
        BigDecimal pct = Decimals.scaled(raw, 2, what);
        BigDecimal bp = pct.movePointRight(2);
        try {
            return bp.intValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("\"" + raw.trim() + "\" is not a usable percentage for " + what);
        }
    }

    /** "1,23,456.78" — Indian digit grouping, always two decimals, for read-only display. */
    public static String format(long paise) {
        boolean neg = paise < 0;
        long abs = Math.abs(paise);
        long rupees = abs / 100;
        long p = abs % 100;
        String r = Long.toString(rupees);
        StringBuilder g = new StringBuilder();
        int len = r.length();
        for (int i = 0; i < len; i++) {
            int fromEnd = len - i;
            // a comma before the last three digits, then before every further two
            if (i > 0 && (fromEnd == 3 || (fromEnd > 3 && (fromEnd - 3) % 2 == 0))) {
                g.append(',');
            }
            g.append(r.charAt(i));
        }
        return (neg ? "-" : "") + g + "." + (p < 10 ? "0" + p : Long.toString(p));
    }

    /** "123456.78" — ungrouped, for pre-filling an input so it round-trips through {@link Decimals#parse}. */
    public static String plain(long paise) {
        long abs = Math.abs(paise);
        long p = abs % 100;
        return (paise < 0 ? "-" : "") + (abs / 100) + "." + (p < 10 ? "0" + p : Long.toString(p));
    }
}

package openmsme.dsr.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/** Risk 6: a stray comma must never become a silent multiplier, and the tool's own pre-fills must round-trip. */
class DecimalsTest {

    @Test
    void acceptsIndianGrouping() {
        assertEquals(new BigDecimal("100000"), Decimals.parse("1,00,000"));
        assertEquals(new BigDecimal("1234567"), Decimals.parse("12,34,567"));
    }

    @Test
    void acceptsInternationalGrouping() {
        assertEquals(new BigDecimal("100000"), Decimals.parse("100,000"));
        assertEquals(new BigDecimal("1000.50"), Decimals.parse("1,000.50"));
    }

    @Test
    void acceptsPlainAndDecimal() {
        assertEquals(new BigDecimal("12.5"), Decimals.parse("12.5"));
        assertEquals(new BigDecimal("0"), Decimals.parse("0"));
    }

    @Test
    void rejectsADecimalComma() {
        // "80,50" is a decimal comma in some locales; here it is neither Indian nor international grouping.
        assertThrows(IllegalArgumentException.class, () -> Decimals.parse("80,50"));
    }

    @Test
    void rejectsShortGroups() {
        assertThrows(IllegalArgumentException.class, () -> Decimals.parse("1,5"));     // would wrongly become 15
        assertThrows(IllegalArgumentException.class, () -> Decimals.parse("1,00,00")); // short last group
        assertThrows(IllegalArgumentException.class, () -> Decimals.parse("10,00"));
    }

    @Test
    void rejectsNegativeAndJunk() {
        assertThrows(IllegalArgumentException.class, () -> Decimals.parse("-5"));
        assertThrows(IllegalArgumentException.class, () -> Decimals.parse("abc"));
        assertThrows(IllegalArgumentException.class, () -> Decimals.parse(""));
        assertThrows(IllegalArgumentException.class, () -> Decimals.parse("1.2.3"));
    }

    @Test
    void messageNamesWhatWasTyped() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Decimals.parse("1,5"));
        assertTrue(e.getMessage().contains("1,5"), e.getMessage());
    }

    @Test
    void scaleIsEnforced() {
        assertThrows(IllegalArgumentException.class, () -> Decimals.scaled("12.3456", 3, "a quantity"));
        assertEquals(new BigDecimal("12.345"), Decimals.scaled("12.345", 3, "a quantity"));
    }

    @Test
    void everyPreFillTheToolWritesReadsBack() {
        // Money.plain is what the UI pre-fills into inputs; it must parse back through the same parser.
        for (long paise : new long[] {0, 5, 100, 4530050, 10000000050L, 1}) {
            assertEquals(paise, Money.parsePaise(Money.plain(paise), "x"), "round-trip of " + paise);
        }
    }
}

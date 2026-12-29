package openmsme.dsr.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/** Risk 1: money is exact paise arithmetic with a stated half-up rounding, never a binary float. */
class MoneyTest {

    @Test
    void parsesRupeesToPaise() {
        assertEquals(45050, Money.parsePaise("450.50", "rate"));
        assertEquals(100000, Money.parsePaise("1,000", "rate"));
        assertEquals(0, Money.parsePaise("0", "rate"));
    }

    @Test
    void refusesMoreThanTwoDecimals() {
        assertThrows(IllegalArgumentException.class, () -> Money.parsePaise("10.005", "rate"));
    }

    @Test
    void multipliesAndRoundsHalfUp() {
        // 450.50 * 10.5 = 4730.25 exactly
        assertEquals(473025, Money.times(45050, new BigDecimal("10.5")));
        // 10.00 * 0.125 = 1.25 -> 125 paise exactly
        assertEquals(125, Money.times(1000, new BigDecimal("0.125")));
        // half-up boundary: 1.00 * 0.005 = 0.005 rupees = 0.5 paise -> rounds up to 1 paisa
        assertEquals(1, Money.times(100, new BigDecimal("0.005")));
    }

    @Test
    void percentIsExactAndHalfUp() {
        assertEquals(1800, Money.percent(10000, 1800));            // 18% of Rs 100 = Rs 18
        assertEquals(95788, Money.percent(532153, 1800));          // 95787.54 -> 95788
        assertEquals(10000, Money.percent(10000, 10000));          // index 100% leaves it unchanged
    }

    @Test
    void parsesPercentageToBasisPoints() {
        assertEquals(1800, Money.parseBasisPoints("18", "GST"));
        assertEquals(11250, Money.parseBasisPoints("112.5", "cost index"));
        assertEquals(0, Money.parseBasisPoints("0", "GST"));
    }

    @Test
    void formatsIndianGrouping() {
        assertEquals("1,23,456.78", Money.format(12345678));
        assertEquals("450.50", Money.format(45050));
        assertEquals("0.00", Money.format(0));
        assertEquals("1,00,000.00", Money.format(10000000));
        assertEquals("10,00,00,000.00", Money.format(10000000000L)); // Rs 10 crore
    }

    @Test
    void plainIsUngroupedForInputs() {
        assertEquals("123456.78", Money.plain(12345678));
        assertEquals("0.05", Money.plain(5));
    }
}

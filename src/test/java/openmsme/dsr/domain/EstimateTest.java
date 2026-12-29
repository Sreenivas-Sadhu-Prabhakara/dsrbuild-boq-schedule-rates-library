package openmsme.dsr.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/** Risks 1-5 at the point they combine: the priced abstract. */
class EstimateTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);

    private Book book() {
        Book b = new Book();
        b.addItem(Fixtures.item("A1", "cum", 45050, 1800, true));  // Rs 450.50/cum, 18%
        b.addItem(Fixtures.item("B2", "sqm", 10000, 500, false));  // Rs 100.00/sqm, 5%, unconfirmed
        return b;
    }

    @Test
    void costIndexAppliesToBaseThenGstToIndexed() {
        Book b = book();
        Project p = b.createProject("Block A", "Delhi", 11250, "CPWD Delhi Oct 2026"); // 112.5%
        b.addLine(p.id(), "A1", new BigDecimal("10.5"));
        Estimate est = Estimate.compile(p, b::lookup, TODAY);
        Estimate.Row r = est.rows().get(0);
        assertEquals(473025, r.baseAmountPaise());      // 450.50 * 10.5
        assertEquals(532153, r.indexedAmountPaise());   // * 1.125, half-up
        assertEquals(95788, r.gstAmountPaise());        // 18% of indexed
        assertEquals(627941, r.totalPaise());
        assertEquals("cum", r.unit());                  // risk 5: unit carried through
    }

    @Test
    void indexOfOneHundredLeavesTheBaseUnchanged() {
        Book b = book();
        Project p = b.createProject("No premium", "Base", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "A1", new BigDecimal("10.5"));
        Estimate.Row r = Estimate.compile(p, b::lookup, TODAY).rows().get(0);
        assertEquals(r.baseAmountPaise(), r.indexedAmountPaise());
    }

    @Test
    void eachProjectKeepsItsOwnCostIndex() {
        Book b = book();
        Project premium = b.createProject("P1", "X", 11250, "note");
        Project base = b.createProject("P2", "Y", Project.BASE_INDEX_BP, "");
        b.addLine(premium.id(), "A1", new BigDecimal("1"));
        b.addLine(base.id(), "A1", new BigDecimal("1"));
        long a = Estimate.compile(premium, b::lookup, TODAY).rows().get(0).indexedAmountPaise();
        long c = Estimate.compile(base, b::lookup, TODAY).rows().get(0).indexedAmountPaise();
        assertEquals(50681, a); // 45050 * 1.125 = 50681.25 -> 50681
        assertEquals(45050, c); // base project untouched by the other's index
    }

    @Test
    void anUnconfirmedRateStampsTheEstimateDraft() {
        Book b = book();
        Project p = b.createProject("E", "Delhi", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "B2", new BigDecimal("3")); // B2 is unconfirmed
        Estimate est = Estimate.compile(p, b::lookup, TODAY);
        assertTrue(est.ready());         // it computes
        assertTrue(est.draft());         // but it is not safe to file
        assertEquals(1, est.unconfirmedCount());
    }

    @Test
    void confirmingTheRateClearsDraft() {
        Book b = book();
        b.updateItem("B2", Fixtures.item("B2", "sqm", 10000, 500, true)); // now confirmed
        Project p = b.createProject("E", "Delhi", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "B2", new BigDecimal("3"));
        assertFalse(Estimate.compile(p, b::lookup, TODAY).draft());
    }

    @Test
    void aMissingItemIsABlockerNotAZeroLine() {
        Book b = book();
        Project p = b.createProject("E", "Delhi", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "A1", new BigDecimal("1"));
        b.addLine(p.id(), "ZZ", new BigDecimal("1")); // not in the library
        Estimate est = Estimate.compile(p, b::lookup, TODAY);
        assertFalse(est.rows().get(1).found());
        assertFalse(est.ready());
        assertTrue(est.draft());
        assertTrue(est.findings().stream()
                .anyMatch(f -> f.severity() == Finding.Severity.BLOCKER && f.message().contains("ZZ")));
    }

    @Test
    void costIndexPremiumWithoutASourceIsFlaggedAndDraft() {
        Book b = book();
        b.updateItem("B2", Fixtures.item("B2", "sqm", 10000, 500, true));
        Project p = b.createProject("E", "Delhi", 11250, ""); // premium, no note
        b.addLine(p.id(), "B2", new BigDecimal("1"));
        Estimate est = Estimate.compile(p, b::lookup, TODAY);
        assertTrue(est.draft());
        assertTrue(est.findings().stream().anyMatch(f -> f.where().equals("cost index")));
    }

    @Test
    void anAmountThatRoundsToZeroIsFlagged() {
        Book b = new Book();
        b.addItem(Fixtures.item("C", "No.", 50, 0, true)); // Rs 0.50
        Project p = b.createProject("E", "X", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "C", new BigDecimal("0.001"));
        Estimate est = Estimate.compile(p, b::lookup, TODAY);
        assertEquals(0, est.rows().get(0).baseAmountPaise());
        assertTrue(est.rows().get(0).roundsToZero());
        assertTrue(est.findings().stream().anyMatch(f -> f.message().contains("rounds to Rs 0.00")));
    }

    @Test
    void anOversizedQuantityIsABlockerNotACrash() {
        // A quantity so large that rate x quantity overflows the integer-paise model. Before the fix this
        // threw an uncaught ArithmeticException on every compile, which bricked /api/state (it compiles every
        // project) and left the whole tool unreachable until the data file was hand-edited.
        Book b = book(); // A1: Rs 450.50/cum, confirmed
        Project p = b.createProject("E", "Delhi", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "A1", new BigDecimal("1"));
        b.addLine(p.id(), "A1", new BigDecimal("99999999999999999999999999999")); // 29 nines
        Estimate est = Estimate.compile(p, b::lookup, TODAY); // must not throw
        assertTrue(est.rows().get(0).priced());
        assertFalse(est.rows().get(1).priced());
        assertTrue(est.rows().get(1).found());   // the item exists; it is the amount that is too big
        assertEquals(1, est.unpriceableCount());
        assertEquals(0, est.missingCount());     // it is not a missing item
        assertFalse(est.ready());                // a blocker keeps it from being tenderable
        assertTrue(est.draft());
        // the good line still totals; the oversized line is left out, never wrapped to a wrong figure
        assertEquals(est.rows().get(0).totalPaise(), est.grandTotalPaise());
        assertTrue(est.findings().stream().anyMatch(f ->
                f.severity() == Finding.Severity.BLOCKER && f.message().contains("too large")));
    }

    @Test
    void taxIsSubtotalledByRate() {
        Book b = new Book();
        b.addItem(Fixtures.item("A1", "cum", 45050, 1800, true));
        b.addItem(Fixtures.item("B2", "sqm", 10000, 1800, true));
        b.addItem(Fixtures.item("C3", "kg", 2000, 500, true));
        Project p = b.createProject("E", "X", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "A1", new BigDecimal("1"));
        b.addLine(p.id(), "B2", new BigDecimal("1"));
        b.addLine(p.id(), "C3", new BigDecimal("1"));
        Estimate est = Estimate.compile(p, b::lookup, TODAY);
        assertEquals(2, est.taxGroups().size()); // 18% group and 5% group
    }

    @Test
    void totalsDoNotDependOnLineOrder() {
        Book b = new Book();
        b.addItem(Fixtures.item("A1", "cum", 45050, 1800, true));
        b.addItem(Fixtures.item("B2", "sqm", 10001, 500, true));
        Project p1 = b.createProject("P1", "X", 11250, "n");
        b.addLine(p1.id(), "A1", new BigDecimal("3.333"));
        b.addLine(p1.id(), "B2", new BigDecimal("7.77"));
        Project p2 = b.createProject("P2", "X", 11250, "n");
        b.addLine(p2.id(), "B2", new BigDecimal("7.77"));
        b.addLine(p2.id(), "A1", new BigDecimal("3.333"));
        assertEquals(Estimate.compile(p1, b::lookup, TODAY).grandTotalPaise(),
                Estimate.compile(p2, b::lookup, TODAY).grandTotalPaise());
    }

    @Test
    void grandTotalIsTheSumOfLineTotals() {
        Book b = book();
        b.updateItem("B2", Fixtures.item("B2", "sqm", 10000, 500, true));
        Project p = b.createProject("E", "Delhi", 11250, "note");
        b.addLine(p.id(), "A1", new BigDecimal("10.5"));
        b.addLine(p.id(), "B2", new BigDecimal("3"));
        Estimate est = Estimate.compile(p, b::lookup, TODAY);
        long sum = est.rows().stream().mapToLong(Estimate.Row::totalPaise).sum();
        assertEquals(sum, est.grandTotalPaise());
        assertEquals(663379, est.grandTotalPaise()); // 627941 + 35438
    }
}

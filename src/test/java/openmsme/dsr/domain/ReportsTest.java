package openmsme.dsr.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/** Risk 7 (a missing item reading as a clean, lower total): the printed abstract must say WHY it is DRAFT,
 *  naming an unpriced line as loudly as an unconfirmed rate so the incomplete grand total is never mistaken
 *  for a finished one. */
class ReportsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);

    private Book book() {
        Book b = new Book();
        b.addItem(Fixtures.item("A1", "cum", 45050, 1800, true)); // confirmed
        return b;
    }

    @Test
    void draftBannerNamesTheUnpricedLineNotOnlyConfirmation() {
        Book b = book();
        Project p = b.createProject("Block A", "Delhi", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "A1", new BigDecimal("2"));   // priced, confirmed
        b.addLine(p.id(), "GHOST", new BigDecimal("5")); // not in library -> unpriced
        Estimate est = Estimate.compile(p, b::lookup, TODAY);

        String html = Reports.abstractHtml(est, TODAY);
        String csv = Reports.abstractCsv(est);
        // The real reason (an unpriced line, incomplete total) must be in the headline of both outputs.
        assertTrue(html.contains("not in the library and not priced"),
                "HTML DRAFT banner must name the unpriced line: " + html);
        assertTrue(csv.startsWith("DRAFT — 1 line is not in the library and not priced"),
                "CSV DRAFT banner must name the unpriced line: " + csv);
        // It must NOT claim the only problem is unconfirmed rates when none are unconfirmed.
        assertFalse(Reports.draftReason(est).contains("not yet confirmed"),
                "no rate is unconfirmed here: " + Reports.draftReason(est));
    }

    @Test
    void draftBannerNamesUnconfirmedRatesWhenThatIsTheReason() {
        Book b = new Book();
        b.addItem(Fixtures.item("U1", "sqm", 10000, 500, false)); // unconfirmed
        Project p = b.createProject("E", "Delhi", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "U1", new BigDecimal("3"));
        Estimate est = Estimate.compile(p, b::lookup, TODAY);
        String reason = Reports.draftReason(est);
        assertTrue(reason.contains("not yet confirmed"), reason);
        assertFalse(reason.contains("not in the library"), reason);
    }

    @Test
    void projectNameWithSpecialCharsIsEscapedInAbstract() {
        Book b = book();
        // A real company name with an ampersand and angle brackets must not break the sheet.
        Project p = b.createProject("Rao & Sons <Pvt>", "M&G Road", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "A1", new BigDecimal("2"));
        Estimate est = Estimate.compile(p, b::lookup, TODAY);
        String html = Reports.abstractHtml(est, TODAY);
        assertTrue(html.contains("Rao &amp; Sons &lt;Pvt&gt;"), "name must be HTML-escaped: " + html);
        assertTrue(html.contains("M&amp;G Road"), "location must be HTML-escaped: " + html);
        assertFalse(html.contains("<Pvt>"), "raw angle brackets leaked into the sheet: " + html);
    }

    @Test
    void readyEstimateCarriesNoDraftStamp() {
        Book b = book();
        Project p = b.createProject("Done", "Delhi", Project.BASE_INDEX_BP, "");
        b.addLine(p.id(), "A1", new BigDecimal("2"));
        Estimate est = Estimate.compile(p, b::lookup, TODAY);
        assertFalse(est.draft());
        assertFalse(Reports.abstractHtml(est, TODAY).contains("DRAFT"));
    }
}

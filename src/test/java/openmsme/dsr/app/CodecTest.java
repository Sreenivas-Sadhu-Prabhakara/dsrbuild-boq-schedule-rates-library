package openmsme.dsr.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import openmsme.dsr.domain.Book;
import openmsme.dsr.domain.ComponentKind;
import openmsme.dsr.domain.Project;
import openmsme.dsr.domain.RateComponent;
import openmsme.dsr.domain.SorItem;

/** The data file must round-trip exactly — rates in paise, quantities and coefficients to the digit. */
class CodecTest {

    private Book sample() {
        Book b = new Book();
        SorItem it = new SorItem("2.5.1");
        it.setHeader("Cement concrete 1:2:4", "cum", "9954", 1800, "Notn 15/2025", "DSR 2023", null, true);
        it.setAnalysis(List.of(
                new RateComponent(ComponentKind.MATERIAL, "Cement", "bag", new BigDecimal("6.336"), 42500),
                new RateComponent(ComponentKind.LABOUR, "Mason", "day", new BigDecimal("0.125"), 85000)
        ), 1500);
        b.addItem(it);
        Project p = b.createProject("Hospital block", "Shimla", 11875, "HP PWD index 2026");
        b.addLine(p.id(), "2.5.1", new BigDecimal("124.750"));
        return b;
    }

    private Book roundTrip(Book b) {
        String json = Json.pretty(Codec.book(b));
        return Codec.book(Json.parseObject(json));
    }

    @Test
    void preservesItemRateAnalysisAndOverheads() {
        Book back = roundTrip(sample());
        SorItem it = back.item("2.5.1");
        assertEquals("cum", it.unit());
        assertEquals(1800, it.gstBasisPoints());
        assertTrue(it.confirmed());
        assertEquals(1500, it.overheadsBasisPoints());
        assertEquals(2, it.analysis().size());
        assertEquals(new BigDecimal("6.336"), it.analysis().get(0).coefficient());
        assertEquals(42500, it.analysis().get(0).basicRatePaise());
        assertEquals(sample().item("2.5.1").builtUpRatePaise(), it.builtUpRatePaise());
    }

    @Test
    void preservesProjectCostIndexAndQuantities() {
        Book back = roundTrip(sample());
        Project p = back.projects().get(0);
        assertEquals(11875, p.costIndexBasisPoints());
        assertEquals("HP PWD index 2026", p.costIndexNote());
        assertEquals(new BigDecimal("124.750"), p.lines().get(0).quantity());
    }

    @Test
    void nextProjectIdSurvives() {
        Book b = sample();
        b.createProject("Second", "X", Project.BASE_INDEX_BP, "");
        Book back = roundTrip(b);
        assertEquals(b.nextProjectId(), back.nextProjectId());
    }

    @Test
    void jsonEscapesAngleBracketsSoAValueCannotCloseATag() {
        Book b = new Book();
        SorItem it = new SorItem("x");
        it.setHeader("</script> drop", "cum", "", 0, "", "", null, true);
        it.setDirectRate(100);
        b.addItem(it);
        String json = Json.write(Codec.book(b));
        assertTrue(json.contains("\\u003c"), "angle brackets must be escaped in JSON output");
    }
}

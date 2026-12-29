package openmsme.dsr.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The analysis-of-rates engine (part of risk 1) and the unit/rate invariants of a library item. */
class ItemTest {

    private SorItem item() {
        SorItem it = new SorItem("2.5.1");
        it.setHeader("Cement concrete 1:2:4", "cum", "9954", 1800, "Notn 15/2025", "DSR 2023 item 2.5.1",
                null, false);
        return it;
    }

    @Test
    void buildsUpRateFromComponentsPlusOverheads() {
        SorItem it = item();
        it.setAnalysis(List.of(
                new RateComponent(ComponentKind.MATERIAL, "Cement", "bag", new BigDecimal("1"), 10000),
                new RateComponent(ComponentKind.MATERIAL, "Aggregate", "cum", new BigDecimal("2.5"), 4000)
        ), 1500); // 15% overheads & profit
        assertEquals(20000, it.analysisSubtotalPaise()); // 10000 + 2.5*4000
        assertEquals(3000, it.overheadsPaise());         // 15% of 20000
        assertEquals(23000, it.builtUpRatePaise());
        assertTrue(it.useAnalysisRate());
        assertEquals(23000, it.effectiveRatePaise());
    }

    @Test
    void componentAmountRoundsHalfUp() {
        RateComponent c = new RateComponent(ComponentKind.LABOUR, "Mason", "day", new BigDecimal("0.00005"), 10000);
        assertEquals(1, c.amountPaise()); // 0.5 paise rounds up
    }

    @Test
    void directRateWinsWhenNoAnalysis() {
        SorItem it = item();
        it.setDirectRate(45050);
        assertFalse(it.useAnalysisRate());
        assertEquals(45050, it.effectiveRatePaise());
    }

    @Test
    void settingAnalysisThenDirectRateSwitchesBack() {
        SorItem it = item();
        it.setAnalysis(List.of(new RateComponent(ComponentKind.MATERIAL, "x", "kg", new BigDecimal("1"), 500)), 0);
        assertTrue(it.useAnalysisRate());
        it.setDirectRate(999);
        assertFalse(it.useAnalysisRate());
        assertEquals(999, it.effectiveRatePaise());
    }

    @Test
    void anItemMustHaveAUnit() {
        SorItem it = new SorItem("x");
        assertThrows(IllegalArgumentException.class,
                () -> it.setHeader("desc", "", "", 1800, "", "", null, true));
    }

    @Test
    void gstOutsideZeroToFortyIsRefused() {
        SorItem it = new SorItem("x");
        assertThrows(IllegalArgumentException.class,
                () -> it.setHeader("desc", "cum", "", 4001, "", "", null, true));
    }
}

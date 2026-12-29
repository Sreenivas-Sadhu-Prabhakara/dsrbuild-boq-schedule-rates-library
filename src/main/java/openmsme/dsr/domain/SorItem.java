package openmsme.dsr.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * One item of a Schedule of Rates (CPWD DSR or a state PWD SOR): a code, a
 * description, the <strong>unit the rate is per</strong>, the rate in paise and
 * the GST rate for its HSN/SAC. The rate may be typed directly or built up from
 * an analysis of rates; when built up, the effective rate is derived from the
 * components and the overheads percentage and is never stored as a separate
 * mutable number.
 *
 * <p>Nothing here is seeded: the published DSR/SOR rates are the operator's to
 * enter and own. Each item carries a {@code source} and a {@code confirmed} flag
 * so the estimate can show which figures have been checked against the schedule.
 */
public final class SorItem {

    private String code;
    private String description;
    private String unit;
    private String hsnSac;
    private int gstBasisPoints;
    private String gstSource;
    private String source;
    private LocalDate effectiveDate;
    private boolean confirmed;
    private boolean useAnalysisRate;
    private long directRatePaise;
    private int overheadsBasisPoints;
    private final List<RateComponent> analysis = new ArrayList<>();

    public SorItem(String code) {
        setCode(code);
    }

    /** The key two codes are compared by: case and surrounding/internal whitespace do not count,
     *  so "2.5.1" and "2.5.1 " are the same item, but "2.5.1" and "2.51" stay different. */
    public static String key(String code) {
        return code == null ? "" : code.replaceAll("\\s+", "").toLowerCase();
    }

    public void setCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("an item needs a code");
        }
        this.code = code.trim();
    }

    public void setHeader(String description, String unit, String hsnSac, int gstBasisPoints,
                          String gstSource, String source, LocalDate effectiveDate, boolean confirmed) {
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("an item needs a description");
        }
        if (unit == null || unit.isBlank()) {
            throw new IllegalArgumentException("an item needs a unit (the rate is per this unit)");
        }
        if (gstBasisPoints < 0 || gstBasisPoints > 4000) {
            throw new IllegalArgumentException("GST must be between 0% and 40%");
        }
        this.description = description.trim();
        this.unit = unit.trim();
        this.hsnSac = hsnSac == null ? "" : hsnSac.trim();
        this.gstBasisPoints = gstBasisPoints;
        this.gstSource = gstSource == null ? "" : gstSource.trim();
        this.source = source == null ? "" : source.trim();
        this.effectiveDate = effectiveDate;
        this.confirmed = confirmed;
    }

    public void setDirectRate(long paise) {
        if (paise < 0) {
            throw new IllegalArgumentException("a rate cannot be negative");
        }
        this.directRatePaise = paise;
        this.useAnalysisRate = false;
    }

    /** Replaces the analysis and switches the item to the built-up rate. */
    public void setAnalysis(List<RateComponent> components, int overheadsBasisPoints) {
        if (overheadsBasisPoints < 0 || overheadsBasisPoints > 10000) {
            throw new IllegalArgumentException("overheads and profit must be between 0% and 100%");
        }
        this.analysis.clear();
        this.analysis.addAll(components);
        this.overheadsBasisPoints = overheadsBasisPoints;
        this.useAnalysisRate = !components.isEmpty();
    }

    public void restore(long directRatePaise, boolean useAnalysisRate, int overheadsBasisPoints,
                 List<RateComponent> components) {
        this.directRatePaise = directRatePaise;
        this.overheadsBasisPoints = overheadsBasisPoints;
        this.analysis.clear();
        this.analysis.addAll(components);
        this.useAnalysisRate = useAnalysisRate;
    }

    public String code() {
        return code;
    }

    public String key() {
        return key(code);
    }

    public String description() {
        return description;
    }

    public String unit() {
        return unit;
    }

    public String hsnSac() {
        return hsnSac;
    }

    public int gstBasisPoints() {
        return gstBasisPoints;
    }

    public String gstSource() {
        return gstSource;
    }

    public String source() {
        return source;
    }

    public LocalDate effectiveDate() {
        return effectiveDate;
    }

    public boolean confirmed() {
        return confirmed;
    }

    public boolean useAnalysisRate() {
        return useAnalysisRate;
    }

    public long directRatePaise() {
        return directRatePaise;
    }

    public int overheadsBasisPoints() {
        return overheadsBasisPoints;
    }

    public List<RateComponent> analysis() {
        return List.copyOf(analysis);
    }

    /** The sum of the analysis components, before overheads, in paise. */
    public long analysisSubtotalPaise() {
        long sum = 0;
        for (RateComponent c : analysis) {
            sum += c.amountPaise();
        }
        return sum;
    }

    public long overheadsPaise() {
        return Money.percent(analysisSubtotalPaise(), overheadsBasisPoints);
    }

    public long builtUpRatePaise() {
        return analysisSubtotalPaise() + overheadsPaise();
    }

    /** The rate actually used in an estimate: built-up when the item has an analysis, else the typed rate. */
    public long effectiveRatePaise() {
        return useAnalysisRate ? builtUpRatePaise() : directRatePaise;
    }
}

package openmsme.dsr.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Compiles a {@link Project}'s BOQ into a priced abstract. Every total is
 * derived here by walking the lines against the current library — nothing is a
 * stored running total. Order of arithmetic, fixed and tested:
 *
 * <ol>
 *   <li>base amount = quantity &times; rate (half-up to paise)</li>
 *   <li>indexed amount = base &times; cost-index factor (half-up to paise)</li>
 *   <li>GST amount = indexed amount &times; the item's GST rate (half-up)</li>
 *   <li>line total = indexed amount + GST amount</li>
 * </ol>
 *
 * The indexed amount is the taxable value, so the cost-index premium is taxed,
 * matching how a works contract is billed on the tendered (indexed) amount.
 */
public final class Estimate {

    /** One priced BOQ line, or a loud error when its item is missing from the library or its amount is
     *  too large to price. {@code priced} is false in both error cases; {@code found} tells them apart. */
    public record Row(int lineIndex, String itemCode, boolean found, String description, String unit,
                      BigDecimal quantity, long ratePaise, long baseAmountPaise, long indexedAmountPaise,
                      int gstBasisPoints, long gstAmountPaise, long totalPaise,
                      boolean confirmed, boolean roundsToZero, boolean priced) {
    }

    /** GST subtotalled by rate, the way it appears on a tax invoice. */
    public record TaxGroup(int gstBasisPoints, long taxablePaise, long gstPaise) {
    }

    private final Project project;
    private final List<Row> rows;
    private final List<Finding> findings;
    private final List<TaxGroup> taxGroups;
    private final long baseTotalPaise;
    private final long indexedTotalPaise;
    private final long gstTotalPaise;
    private final long grandTotalPaise;
    private final int unconfirmedCount;

    private Estimate(Project project, List<Row> rows, List<Finding> findings, List<TaxGroup> taxGroups,
                     long baseTotalPaise, long indexedTotalPaise, long gstTotalPaise,
                     long grandTotalPaise, int unconfirmedCount) {
        this.project = project;
        this.rows = rows;
        this.findings = findings;
        this.taxGroups = taxGroups;
        this.baseTotalPaise = baseTotalPaise;
        this.indexedTotalPaise = indexedTotalPaise;
        this.gstTotalPaise = gstTotalPaise;
        this.grandTotalPaise = grandTotalPaise;
        this.unconfirmedCount = unconfirmedCount;
    }

    public static Estimate compile(Project project, Function<String, SorItem> library, LocalDate today) {
        List<Row> rows = new ArrayList<>();
        List<Finding> findings = new ArrayList<>();
        Map<Integer, long[]> byRate = new LinkedHashMap<>();
        long baseTotal = 0;
        long indexedTotal = 0;
        long gstTotal = 0;
        long grandTotal = 0;
        int unconfirmed = 0;
        int index = project.costIndexBasisPoints();

        List<BoqLine> lines = project.lines();
        for (int i = 0; i < lines.size(); i++) {
            BoqLine line = lines.get(i);
            SorItem item = library.apply(SorItem.key(line.itemCode()));
            if (item == null) {
                rows.add(new Row(i, line.itemCode(), false, "", "", line.quantity(),
                        0, 0, 0, 0, 0, 0, false, false, false));
                findings.add(Finding.blocker("line " + (i + 1),
                        "item \"" + line.itemCode() + "\" is not in the rate library — the estimate is incomplete"));
                continue;
            }
            long rate = item.effectiveRatePaise();
            long base;
            long indexed;
            long gst;
            long total;
            long nBase;
            long nIndexed;
            long nGst;
            long nGrand;
            try {
                base = Money.times(rate, line.quantity());
                indexed = Money.percent(base, index);
                gst = Money.percent(indexed, item.gstBasisPoints());
                total = Math.addExact(indexed, gst);
                nBase = Math.addExact(baseTotal, base);
                nIndexed = Math.addExact(indexedTotal, indexed);
                nGst = Math.addExact(gstTotal, gst);
                nGrand = Math.addExact(grandTotal, total);
            } catch (ArithmeticException tooLarge) {
                // The amount does not fit the integer-paise model, or the running total would. Price no
                // line past the representable range rather than crash, or wrap to a wrong (negative) total.
                rows.add(new Row(i, item.code(), true, item.description(), item.unit(), line.quantity(),
                        rate, 0, 0, item.gstBasisPoints(), 0, 0, item.confirmed(), false, false));
                findings.add(Finding.blocker("line " + (i + 1),
                        "\"" + item.code() + "\" — the amount (rate x quantity " + line.quantity().toPlainString()
                                + ") is too large for this tool to price; reduce the quantity or check the unit"));
                continue;
            }
            boolean roundsToZero = rate > 0 && line.quantity().signum() > 0 && base == 0;

            rows.add(new Row(i, item.code(), true, item.description(), item.unit(), line.quantity(),
                    rate, base, indexed, item.gstBasisPoints(), gst, total, item.confirmed(), roundsToZero, true));

            baseTotal = nBase;
            indexedTotal = nIndexed;
            gstTotal = nGst;
            grandTotal = nGrand;
            long[] acc = byRate.computeIfAbsent(item.gstBasisPoints(), k -> new long[2]);
            acc[0] += indexed;
            acc[1] += gst;

            if (!item.confirmed()) {
                unconfirmed++;
                findings.add(Finding.warning("line " + (i + 1),
                        "\"" + item.code() + "\" — its rate and tax are not yet confirmed against the schedule"));
            }
            if (roundsToZero) {
                findings.add(Finding.warning("line " + (i + 1),
                        "\"" + item.code() + "\" priced at Rs " + Money.format(rate) + "/" + item.unit()
                                + " and quantity " + line.quantity().toPlainString()
                                + " rounds to Rs 0.00 — check the quantity and unit"));
            }
        }

        if (lines.isEmpty()) {
            findings.add(Finding.warning("estimate", "no BOQ lines yet — add items from the rate library"));
        }
        if (project.hasCostIndexPremium() && project.costIndexNote().isBlank()) {
            findings.add(Finding.warning("cost index",
                    "a cost index of " + percentText(index) + "% is applied but no station, date or source is noted"));
        }

        List<TaxGroup> groups = new ArrayList<>();
        for (Map.Entry<Integer, long[]> e : byRate.entrySet()) {
            groups.add(new TaxGroup(e.getKey(), e.getValue()[0], e.getValue()[1]));
        }

        return new Estimate(project, List.copyOf(rows), List.copyOf(findings), List.copyOf(groups),
                baseTotal, indexedTotal, gstTotal, grandTotal, unconfirmed);
    }

    public static String percentText(int basisPoints) {
        return Money.format(basisPoints).replace(",", "");
    }

    public Project project() {
        return project;
    }

    public List<Row> rows() {
        return rows;
    }

    public List<Finding> findings() {
        return findings;
    }

    public List<TaxGroup> taxGroups() {
        return taxGroups;
    }

    public long baseTotalPaise() {
        return baseTotalPaise;
    }

    public long indexedTotalPaise() {
        return indexedTotalPaise;
    }

    public long gstTotalPaise() {
        return gstTotalPaise;
    }

    public long grandTotalPaise() {
        return grandTotalPaise;
    }

    public int unconfirmedCount() {
        return unconfirmedCount;
    }

    public int missingCount() {
        return (int) rows.stream().filter(r -> !r.found()).count();
    }

    /** Lines whose item exists but whose amount is too large for the integer-paise model, so they are unpriced. */
    public int unpriceableCount() {
        return (int) rows.stream().filter(r -> r.found() && !r.priced()).count();
    }

    public long blockerCount() {
        return findings.stream().filter(f -> f.severity() == Finding.Severity.BLOCKER).count();
    }

    /** True when every line priced against a real item and there is at least one line. */
    public boolean ready() {
        return blockerCount() == 0 && !rows.isEmpty();
    }

    /** True when any figure used is not yet confirmed; such an abstract is stamped DRAFT. */
    public boolean draft() {
        return !ready() || unconfirmedCount > 0
                || (project.hasCostIndexPremium() && project.costIndexNote().isBlank());
    }
}

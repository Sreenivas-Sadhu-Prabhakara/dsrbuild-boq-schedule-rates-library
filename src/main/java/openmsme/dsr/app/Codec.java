package openmsme.dsr.app;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import openmsme.dsr.domain.Book;
import openmsme.dsr.domain.BoqLine;
import openmsme.dsr.domain.ComponentKind;
import openmsme.dsr.domain.Estimate;
import openmsme.dsr.domain.Finding;
import openmsme.dsr.domain.Money;
import openmsme.dsr.domain.Project;
import openmsme.dsr.domain.RateComponent;
import openmsme.dsr.domain.SorItem;

/** Converts the domain to and from the plain maps and lists {@link Json} reads and writes. */
final class Codec {

    static final int FORMAT = 1;

    private Codec() {
    }

    // ---------- the data file ----------

    static Map<String, Object> book(Book book) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", FORMAT);
        m.put("nextProjectId", book.nextProjectId());
        List<Object> items = new ArrayList<>();
        for (SorItem it : book.items()) {
            items.add(item(it));
        }
        m.put("items", items);
        List<Object> projects = new ArrayList<>();
        for (Project p : book.projects()) {
            projects.add(project(p));
        }
        m.put("projects", projects);
        return m;
    }

    static Book book(Map<String, Object> m) {
        List<SorItem> items = new ArrayList<>();
        for (Object o : list(m, "items")) {
            items.add(item(asMap(o)));
        }
        List<Project> projects = new ArrayList<>();
        for (Object o : list(m, "projects")) {
            projects.add(project(asMap(o)));
        }
        Book book = new Book();
        book.restore(items, projects, integer(m, "nextProjectId", 1));
        return book;
    }

    static Map<String, Object> item(SorItem it) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", it.code());
        m.put("description", it.description());
        m.put("unit", it.unit());
        m.put("hsnSac", it.hsnSac());
        m.put("gstBp", it.gstBasisPoints());
        m.put("gstSource", it.gstSource());
        m.put("source", it.source());
        m.put("effectiveDate", it.effectiveDate() == null ? "" : it.effectiveDate().toString());
        m.put("confirmed", it.confirmed());
        m.put("useAnalysisRate", it.useAnalysisRate());
        m.put("directRatePaise", it.directRatePaise());
        m.put("overheadsBp", it.overheadsBasisPoints());
        List<Object> comps = new ArrayList<>();
        for (RateComponent c : it.analysis()) {
            comps.add(component(c));
        }
        m.put("analysis", comps);
        return m;
    }

    static SorItem item(Map<String, Object> m) {
        SorItem it = new SorItem(str(m, "code"));
        it.setHeader(str(m, "description"), str(m, "unit"), str(m, "hsnSac"), integer(m, "gstBp", 0),
                str(m, "gstSource"), str(m, "source"), date(m, "effectiveDate"), bool(m, "confirmed"));
        List<RateComponent> comps = new ArrayList<>();
        for (Object o : list(m, "analysis")) {
            comps.add(component(asMap(o)));
        }
        it.restore(lng(m, "directRatePaise"), bool(m, "useAnalysisRate"), integer(m, "overheadsBp", 0), comps);
        return it;
    }

    static Map<String, Object> component(RateComponent c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("kind", c.kind().name());
        m.put("description", c.description());
        m.put("unit", c.unit());
        m.put("coefficient", c.coefficient().toPlainString());
        m.put("basicRatePaise", c.basicRatePaise());
        return m;
    }

    static RateComponent component(Map<String, Object> m) {
        return new RateComponent(ComponentKind.parse(str(m, "kind")), str(m, "description"), str(m, "unit"),
                decimal(m, "coefficient"), lng(m, "basicRatePaise"));
    }

    static Map<String, Object> project(Project p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id());
        m.put("name", p.name());
        m.put("location", p.location());
        m.put("costIndexBp", p.costIndexBasisPoints());
        m.put("costIndexNote", p.costIndexNote());
        List<Object> lines = new ArrayList<>();
        for (BoqLine l : p.lines()) {
            Map<String, Object> lm = new LinkedHashMap<>();
            lm.put("itemCode", l.itemCode());
            lm.put("quantity", l.quantity().toPlainString());
            lines.add(lm);
        }
        m.put("lines", lines);
        return m;
    }

    static Project project(Map<String, Object> m) {
        Project p = new Project(str(m, "id"));
        p.setHeader(str(m, "name"), str(m, "location"), integer(m, "costIndexBp", Project.BASE_INDEX_BP),
                str(m, "costIndexNote"));
        for (Object o : list(m, "lines")) {
            Map<String, Object> lm = asMap(o);
            p.restoreLine(new BoqLine(str(lm, "itemCode"), decimal(lm, "quantity")));
        }
        return p;
    }

    // ---------- API views ----------

    static Map<String, Object> itemView(SorItem it, List<String> usedIn) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", it.code());
        m.put("description", it.description());
        m.put("unit", it.unit());
        m.put("hsnSac", it.hsnSac());
        m.put("gstBp", it.gstBasisPoints());
        m.put("gstPercent", percent(it.gstBasisPoints()));
        m.put("gstSource", it.gstSource());
        m.put("source", it.source());
        m.put("effectiveDate", it.effectiveDate() == null ? "" : it.effectiveDate().toString());
        m.put("confirmed", it.confirmed());
        m.put("useAnalysisRate", it.useAnalysisRate());
        m.put("directRatePaise", it.directRatePaise());
        m.put("directRateInput", Money.plain(it.directRatePaise()));
        m.put("overheadsBp", it.overheadsBasisPoints());
        m.put("overheadsPercent", percent(it.overheadsBasisPoints()));
        List<Object> comps = new ArrayList<>();
        for (RateComponent c : it.analysis()) {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("kind", c.kind().name());
            cm.put("kindLabel", c.kind().label());
            cm.put("description", c.description());
            cm.put("unit", c.unit());
            cm.put("coefficient", c.coefficient().toPlainString());
            cm.put("basicRateInput", Money.plain(c.basicRatePaise()));
            cm.put("basicRate", Money.format(c.basicRatePaise()));
            cm.put("amount", Money.format(c.amountPaise()));
            comps.add(cm);
        }
        m.put("analysis", comps);
        m.put("subtotal", Money.format(it.analysisSubtotalPaise()));
        m.put("overheads", Money.format(it.overheadsPaise()));
        m.put("builtUpRate", Money.format(it.builtUpRatePaise()));
        m.put("effectiveRate", Money.format(it.effectiveRatePaise()));
        m.put("usedIn", usedIn);
        return m;
    }

    static Map<String, Object> itemSummary(SorItem it) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", it.code());
        m.put("description", it.description());
        m.put("unit", it.unit());
        m.put("effectiveRate", Money.format(it.effectiveRatePaise()));
        m.put("gstPercent", percent(it.gstBasisPoints()));
        m.put("confirmed", it.confirmed());
        m.put("hasAnalysis", !it.analysis().isEmpty());
        return m;
    }

    static Map<String, Object> estimateView(Estimate est) {
        Project p = est.project();
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> pm = new LinkedHashMap<>();
        pm.put("id", p.id());
        pm.put("name", p.name());
        pm.put("location", p.location());
        pm.put("costIndexBp", p.costIndexBasisPoints());
        pm.put("costIndexPercent", percent(p.costIndexBasisPoints()));
        pm.put("costIndexInput", percent(p.costIndexBasisPoints()));
        pm.put("costIndexNote", p.costIndexNote());
        m.put("project", pm);
        m.put("ready", est.ready());
        m.put("draft", est.draft());
        m.put("unconfirmedCount", est.unconfirmedCount());
        m.put("missingCount", est.missingCount());
        List<Object> rows = new ArrayList<>();
        for (Estimate.Row r : est.rows()) {
            Map<String, Object> rm = new LinkedHashMap<>();
            rm.put("lineIndex", r.lineIndex());
            rm.put("itemCode", r.itemCode());
            rm.put("found", r.found());
            rm.put("priced", r.priced());
            rm.put("description", r.description());
            rm.put("unit", r.unit());
            rm.put("quantity", r.quantity().toPlainString());
            rm.put("confirmed", r.confirmed());
            rm.put("roundsToZero", r.roundsToZero());
            rm.put("rate", Money.format(r.ratePaise()));
            rm.put("base", Money.format(r.baseAmountPaise()));
            rm.put("indexed", Money.format(r.indexedAmountPaise()));
            rm.put("gstPercent", percent(r.gstBasisPoints()));
            rm.put("gst", Money.format(r.gstAmountPaise()));
            rm.put("total", Money.format(r.totalPaise()));
            rows.add(rm);
        }
        m.put("rows", rows);
        List<Object> groups = new ArrayList<>();
        for (Estimate.TaxGroup g : est.taxGroups()) {
            Map<String, Object> gm = new LinkedHashMap<>();
            gm.put("gstPercent", percent(g.gstBasisPoints()));
            gm.put("taxable", Money.format(g.taxablePaise()));
            gm.put("gst", Money.format(g.gstPaise()));
            groups.add(gm);
        }
        m.put("taxGroups", groups);
        m.put("baseTotal", Money.format(est.baseTotalPaise()));
        m.put("indexedTotal", Money.format(est.indexedTotalPaise()));
        m.put("gstTotal", Money.format(est.gstTotalPaise()));
        m.put("grandTotal", Money.format(est.grandTotalPaise()));
        List<Object> fs = new ArrayList<>();
        for (Finding f : est.findings()) {
            Map<String, Object> fm = new LinkedHashMap<>();
            fm.put("severity", f.severity().name());
            fm.put("where", f.where());
            fm.put("message", f.message());
            fs.add(fm);
        }
        m.put("findings", fs);
        return m;
    }

    static Map<String, Object> projectSummary(Estimate est) {
        Project p = est.project();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id());
        m.put("name", p.name());
        m.put("location", p.location());
        m.put("costIndexPercent", percent(p.costIndexBasisPoints()));
        m.put("lineCount", p.lines().size());
        m.put("grandTotal", Money.format(est.grandTotalPaise()));
        m.put("ready", est.ready());
        m.put("draft", est.draft());
        return m;
    }

    static String percent(int basisPoints) {
        return Estimate.percentText(basisPoints);
    }

    // ---------- field helpers ----------

    @SuppressWarnings("unchecked")
    static Map<String, Object> asMap(Object o) {
        if (o instanceof Map) {
            return (Map<String, Object>) o;
        }
        throw new IllegalArgumentException("expected a JSON object");
    }

    static List<Object> list(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v == null) {
            return List.of();
        }
        if (v instanceof List<?> l) {
            return new ArrayList<>(l);
        }
        throw new IllegalArgumentException(k + " must be a list");
    }

    static String str(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v == null) {
            return "";
        }
        if (v instanceof String s) {
            return s;
        }
        if (v instanceof BigDecimal || v instanceof Boolean) {
            return v.toString();
        }
        throw new IllegalArgumentException(k + " must be text");
    }

    static boolean bool(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v == null) {
            return false;
        }
        if (v instanceof Boolean b) {
            return b;
        }
        throw new IllegalArgumentException(k + " must be true or false");
    }

    static int integer(Map<String, Object> m, String k, int fallback) {
        Object v = m.get(k);
        if (v == null || (v instanceof String s && s.isBlank())) {
            return fallback;
        }
        try {
            if (v instanceof BigDecimal d) {
                return d.intValueExact();
            }
            if (v instanceof String s) {
                return Integer.parseInt(s.trim());
            }
        } catch (ArithmeticException | NumberFormatException e) {
            // fall through to the error below
        }
        throw new IllegalArgumentException(k + " must be a whole number");
    }

    static long lng(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v == null || (v instanceof String s && s.isBlank())) {
            return 0L;
        }
        try {
            if (v instanceof BigDecimal d) {
                return d.longValueExact();
            }
            if (v instanceof String s) {
                return Long.parseLong(s.trim());
            }
        } catch (ArithmeticException | NumberFormatException e) {
            // fall through
        }
        throw new IllegalArgumentException(k + " must be a whole number");
    }

    /** A canonical decimal the tool wrote itself (plain, no grouping); kept exact. */
    static BigDecimal decimal(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v instanceof BigDecimal d) {
            return d;
        }
        String s = str(m, k).trim();
        if (s.isEmpty()) {
            throw new IllegalArgumentException(k + " is missing");
        }
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(k + " \"" + s + "\" is not a number");
        }
    }

    static LocalDate date(Map<String, Object> m, String k) {
        String s = str(m, k).trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(k + " \"" + s + "\" is not a date (use YYYY-MM-DD)");
        }
    }
}

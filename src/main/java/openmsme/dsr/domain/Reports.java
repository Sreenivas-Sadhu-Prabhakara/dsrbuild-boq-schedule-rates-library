package openmsme.dsr.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders the two printable/exportable documents — the abstract of cost and an
 * analysis of rates. The field layout of these sheets is <strong>this tool's own
 * working layout</strong>, not a prescribed government form; the pages and the
 * README say so. Money shows with its unit; a DRAFT estimate is stamped DRAFT
 * at the top of every rendering.
 */
public final class Reports {

    private Reports() {
    }

    /** Why an estimate is DRAFT, naming unpriced (missing) lines as loudly as unconfirmed ones so a
     *  printed abstract never reads as merely needing a tick when its total is actually incomplete. */
    static String draftReason(Estimate est) {
        List<String> bits = new ArrayList<>();
        int missing = est.missingCount();
        if (missing > 0) {
            bits.add(missing + (missing == 1 ? " line is" : " lines are")
                    + " not in the library and not priced, so this total is incomplete");
        }
        int tooLarge = est.unpriceableCount();
        if (tooLarge > 0) {
            bits.add(tooLarge + (tooLarge == 1 ? " line is" : " lines are")
                    + " too large to price and left out of the total");
        }
        int unconfirmed = est.unconfirmedCount();
        if (unconfirmed > 0) {
            bits.add(unconfirmed + (unconfirmed == 1 ? " rate is" : " rates are")
                    + " not yet confirmed against the schedule");
        }
        Project p = est.project();
        if (p.hasCostIndexPremium() && p.costIndexNote().isBlank()) {
            bits.add("the cost-index premium has no source noted");
        }
        if (bits.isEmpty()) {
            bits.add("some figures are not confirmed against the schedule");
        }
        return String.join("; ", bits) + ".";
    }

    // ---------- abstract of cost ----------

    public static String abstractHtml(Estimate est, LocalDate today) {
        Project p = est.project();
        StringBuilder b = new StringBuilder();
        head(b, "Abstract of cost — " + p.name());
        b.append("<body class=\"sheet\"><main class=\"wrap\">");
        b.append("<h1>Abstract of cost</h1>");
        if (est.draft()) {
            b.append("<p class=\"verdict bad\">DRAFT — ").append(esc(draftReason(est)))
             .append(" Do not tender or file until confirmed.</p>");
        } else if (est.ready()) {
            b.append("<p class=\"verdict ok\">All ").append(est.rows().size())
             .append(" lines priced against confirmed library rates.</p>");
        }
        b.append("<table class=\"meta\">");
        meta(b, "Estimate", p.name());
        meta(b, "Location", p.location().isEmpty() ? "—" : p.location());
        meta(b, "Cost index applied", Estimate.percentText(p.costIndexBasisPoints()) + "%"
                + (p.costIndexNote().isEmpty() ? "" : " — " + p.costIndexNote()));
        meta(b, "Prepared on", today.toString());
        b.append("</table>");

        b.append("<table class=\"index\"><thead><tr>")
         .append("<th>#</th><th>Item code</th><th>Description</th><th>Unit</th>")
         .append("<th class=\"num\">Quantity</th><th class=\"num\">Rate (Rs)</th>")
         .append("<th class=\"num\">Amount (Rs)</th><th class=\"num\">Indexed (Rs)</th>")
         .append("<th class=\"num\">GST</th><th class=\"num\">GST (Rs)</th>")
         .append("<th class=\"num\">Line total (Rs)</th></tr></thead><tbody>");
        int n = 1;
        for (Estimate.Row r : est.rows()) {
            if (!r.priced()) {
                String why = r.found() ? "AMOUNT TOO LARGE TO PRICE" : "NOT IN LIBRARY";
                b.append("<tr class=\"bad\"><td>").append(n++).append("</td><td>").append(esc(r.itemCode()))
                 .append("</td><td colspan=\"9\"><strong>").append(why)
                 .append("</strong> — this line is not priced</td></tr>");
                continue;
            }
            b.append("<tr><td>").append(n++).append("</td>")
             .append("<td>").append(esc(r.itemCode())).append(r.confirmed() ? "" : " *").append("</td>")
             .append("<td>").append(esc(r.description())).append("</td>")
             .append("<td>").append(esc(r.unit())).append("</td>")
             .append(num(r.quantity().toPlainString()))
             .append(num(Money.format(r.ratePaise())))
             .append(num(Money.format(r.baseAmountPaise())))
             .append(num(Money.format(r.indexedAmountPaise())))
             .append(num(pct(r.gstBasisPoints())))
             .append(num(Money.format(r.gstAmountPaise())))
             .append(num(Money.format(r.totalPaise())))
             .append("</tr>");
        }
        b.append("</tbody><tfoot>");
        foot(b, "Amount before index", est.baseTotalPaise());
        foot(b, "Indexed amount (taxable)", est.indexedTotalPaise());
        for (Estimate.TaxGroup g : est.taxGroups()) {
            foot(b, "GST at " + pct(g.gstBasisPoints()) + " on Rs " + Money.format(g.taxablePaise()), g.gstPaise());
        }
        foot(b, "Total GST", est.gstTotalPaise());
        b.append("<tr class=\"grand\"><th colspan=\"10\">Grand total</th><td class=\"num\">")
         .append(Money.format(est.grandTotalPaise())).append("</td></tr>");
        b.append("</tfoot></table>");

        if (!est.findings().isEmpty()) {
            b.append("<h2>Notes</h2><ul class=\"findings\">");
            for (Finding f : est.findings()) {
                b.append("<li class=\"").append(f.severity() == Finding.Severity.BLOCKER ? "bad" : "warn")
                 .append("\"><strong>").append(f.severity() == Finding.Severity.BLOCKER ? "blocker" : "check")
                 .append("</strong> ").append(esc(f.where())).append(": ").append(esc(f.message())).append("</li>");
            }
            b.append("</ul>");
        }
        b.append("<p class=\"legend\">* rate/tax not yet confirmed against the schedule. "
                + "Rates are those you entered in the library; this tool does not publish any Schedule of Rates. "
                + "GST rates and the cost-index factor are the figures you set — confirm them against the current "
                + "notifications and your station's cost index before tendering. "
                + "This abstract layout is this tool's own, not a prescribed form.</p>");
        b.append("</main></body></html>");
        return b.toString();
    }

    public static String abstractCsv(Estimate est) {
        Project p = est.project();
        StringBuilder b = new StringBuilder();
        if (est.draft()) {
            b.append("DRAFT — ").append(draftReason(est)).append(" Do not tender or file.\n");
        }
        b.append(csv("Estimate", p.name(), "Location", p.location(),
                "Cost index %", Estimate.percentText(p.costIndexBasisPoints()), "Cost index note", p.costIndexNote()));
        b.append(csv("#", "Item code", "Confirmed", "Description", "Unit", "Quantity", "Rate (Rs)",
                "Amount (Rs)", "Indexed (Rs)", "GST %", "GST (Rs)", "Line total (Rs)"));
        int n = 1;
        for (Estimate.Row r : est.rows()) {
            if (!r.priced()) {
                b.append(csv(Integer.toString(n++), r.itemCode(),
                        r.found() ? "AMOUNT TOO LARGE TO PRICE" : "NOT IN LIBRARY",
                        "", "", r.quantity().toPlainString(), "", "", "", "", "", ""));
                continue;
            }
            b.append(csv(Integer.toString(n++), r.itemCode(), r.confirmed() ? "yes" : "no",
                    r.description(), r.unit(), r.quantity().toPlainString(), Money.plain(r.ratePaise()),
                    Money.plain(r.baseAmountPaise()), Money.plain(r.indexedAmountPaise()),
                    pct(r.gstBasisPoints()), Money.plain(r.gstAmountPaise()), Money.plain(r.totalPaise())));
        }
        b.append(csv("", "", "", "", "", "", "Amount before index", Money.plain(est.baseTotalPaise()),
                "Indexed (taxable)", Money.plain(est.indexedTotalPaise()),
                "Total GST", Money.plain(est.gstTotalPaise())));
        b.append(csv("", "", "", "", "", "", "", "", "", "", "Grand total", Money.plain(est.grandTotalPaise())));
        return b.toString();
    }

    // ---------- analysis of rates ----------

    public static String analysisHtml(SorItem item, LocalDate today) {
        StringBuilder b = new StringBuilder();
        head(b, "Analysis of rates — " + item.code());
        b.append("<body class=\"sheet\"><main class=\"wrap\">");
        b.append("<h1>Analysis of rates</h1>");
        b.append("<table class=\"meta\">");
        meta(b, "Item code", item.code());
        meta(b, "Description", item.description());
        meta(b, "Per unit", item.unit());
        meta(b, "Source", item.source().isEmpty() ? "— (not recorded)" : item.source());
        meta(b, "Prepared on", today.toString());
        b.append("</table>");
        if (item.analysis().isEmpty()) {
            b.append("<p class=\"verdict bad\">This item has no analysis of rates. Its rate of Rs ")
             .append(Money.format(item.directRatePaise())).append(" per ").append(esc(item.unit()))
             .append(" was entered directly.</p></main></body></html>");
            return b.toString();
        }
        b.append("<table class=\"index\"><thead><tr><th>Kind</th><th>Description</th><th>Unit</th>")
         .append("<th class=\"num\">Coefficient</th><th class=\"num\">Basic rate (Rs)</th>")
         .append("<th class=\"num\">Amount (Rs)</th></tr></thead><tbody>");
        for (RateComponent c : item.analysis()) {
            b.append("<tr><td>").append(esc(c.kind().label())).append("</td>")
             .append("<td>").append(esc(c.description())).append("</td>")
             .append("<td>").append(esc(c.unit())).append("</td>")
             .append(num(c.coefficient().toPlainString()))
             .append(num(Money.format(c.basicRatePaise())))
             .append(num(Money.format(c.amountPaise()))).append("</tr>");
        }
        b.append("</tbody><tfoot>");
        foot5(b, "Cost of materials, labour and machinery", item.analysisSubtotalPaise());
        foot5(b, "Add contractor's profit and overheads (" + pct(item.overheadsBasisPoints()) + ")",
                item.overheadsPaise());
        b.append("<tr class=\"grand\"><th colspan=\"5\">Rate per ").append(esc(item.unit()))
         .append("</th><td class=\"num\">").append(Money.format(item.builtUpRatePaise())).append("</td></tr>");
        b.append("</tfoot></table>");
        b.append("<p class=\"legend\">The overheads-and-profit percentage is the figure you set — a Schedule of Rates "
                + "states its own; confirm it against the current schedule. Basic rates are those you entered. "
                + "This analysis layout is this tool's own, not a prescribed form.</p>");
        b.append("</main></body></html>");
        return b.toString();
    }

    public static String analysisCsv(SorItem item) {
        StringBuilder b = new StringBuilder();
        b.append(csv("Item code", item.code(), "Description", item.description(), "Per unit", item.unit()));
        if (item.analysis().isEmpty()) {
            b.append(csv("No analysis; direct rate (Rs)", Money.plain(item.directRatePaise())));
            return b.toString();
        }
        b.append(csv("Kind", "Description", "Unit", "Coefficient", "Basic rate (Rs)", "Amount (Rs)"));
        for (RateComponent c : item.analysis()) {
            b.append(csv(c.kind().label(), c.description(), c.unit(), c.coefficient().toPlainString(),
                    Money.plain(c.basicRatePaise()), Money.plain(c.amountPaise())));
        }
        b.append(csv("", "", "", "", "Subtotal", Money.plain(item.analysisSubtotalPaise())));
        b.append(csv("", "", "", "", "Overheads & profit " + pct(item.overheadsBasisPoints()),
                Money.plain(item.overheadsPaise())));
        b.append(csv("", "", "", "", "Rate per " + item.unit(), Money.plain(item.builtUpRatePaise())));
        return b.toString();
    }

    // ---------- helpers ----------

    private static void head(StringBuilder b, String title) {
        b.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\">")
         .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
         .append("<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'self'; base-uri 'self'; "
                 + "img-src 'self' data:; style-src 'self'; script-src 'self'; font-src 'self'\">")
         .append("<meta name=\"robots\" content=\"noindex, nofollow\">")
         .append("<title>").append(esc(title)).append(" · Open MSME</title>")
         .append("<link rel=\"icon\" href=\"/assets/favicon.svg\" type=\"image/svg+xml\">")
         .append("<script src=\"/assets/theme-init.js\"></script>")
         .append("<link rel=\"stylesheet\" href=\"/assets/style.css\">")
         .append("<link rel=\"stylesheet\" href=\"/assets/accent.css\">")
         .append("<link rel=\"stylesheet\" href=\"/assets/app.css\"></head>");
    }

    private static void meta(StringBuilder b, String k, String v) {
        b.append("<tr><th>").append(esc(k)).append("</th><td>").append(esc(v)).append("</td></tr>");
    }

    private static void foot(StringBuilder b, String label, long paise) {
        b.append("<tr class=\"sub\"><th colspan=\"10\">").append(esc(label))
         .append("</th><td class=\"num\">").append(Money.format(paise)).append("</td></tr>");
    }

    private static void foot5(StringBuilder b, String label, long paise) {
        b.append("<tr class=\"sub\"><th colspan=\"5\">").append(esc(label))
         .append("</th><td class=\"num\">").append(Money.format(paise)).append("</td></tr>");
    }

    private static String num(String s) {
        return "<td class=\"num\">" + esc(s) + "</td>";
    }

    private static String pct(int basisPoints) {
        return Estimate.percentText(basisPoints) + "%";
    }

    private static String csv(String... cells) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                b.append(',');
            }
            String c = cells[i] == null ? "" : cells[i];
            if (c.contains(",") || c.contains("\"") || c.contains("\n")) {
                b.append('"').append(c.replace("\"", "\"\"")).append('"');
            } else {
                b.append(c);
            }
        }
        return b.append('\n').toString();
    }

    static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&' -> b.append("&amp;");
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '"' -> b.append("&quot;");
                case '\'' -> b.append("&#39;");
                default -> b.append(c);
            }
        }
        return b.toString();
    }
}

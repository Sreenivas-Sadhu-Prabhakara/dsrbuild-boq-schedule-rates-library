package openmsme.dsr.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import openmsme.dsr.domain.Book;
import openmsme.dsr.domain.ComponentKind;
import openmsme.dsr.domain.Decimals;
import openmsme.dsr.domain.Estimate;
import openmsme.dsr.domain.Money;
import openmsme.dsr.domain.Project;
import openmsme.dsr.domain.RateComponent;
import openmsme.dsr.domain.Reports;
import openmsme.dsr.domain.SorItem;

/**
 * The local web interface and its JSON API, on the JDK's built-in HTTP server.
 * Same-origin only; served from the jar's resources; no outbound request.
 */
final class Server {

    private static final int MAX_BODY = 1 << 20;

    private final Store store;
    private final Clock clock;
    private final HttpServer http;

    Server(Store store, Clock clock, InetSocketAddress addr) throws IOException {
        this.store = store;
        this.clock = clock;
        this.http = HttpServer.create(addr, 0);
        http.createContext("/api/", this::api);
        http.createContext("/", this::asset);
    }

    void start() {
        http.start();
    }

    void stop() {
        http.stop(0);
    }

    InetSocketAddress address() {
        return http.getAddress();
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    // ---------- static files ----------

    private static final Map<String, String> TYPES = Map.of(
            "html", "text/html; charset=utf-8", "css", "text/css; charset=utf-8",
            "js", "text/javascript; charset=utf-8", "svg", "image/svg+xml");

    private void asset(HttpExchange ex) throws IOException {
        try (ex) {
            if (!"GET".equals(ex.getRequestMethod()) && !"HEAD".equals(ex.getRequestMethod())) {
                send(ex, 405, "text/plain; charset=utf-8", "method not allowed");
                return;
            }
            String p = ex.getRequestURI().getPath();
            if (p.equals("/")) {
                p = "/index.html";
            }
            if (p.contains("..") || p.contains("\\") || !p.matches("/[A-Za-z0-9_./-]+")) {
                send(ex, 404, "text/plain; charset=utf-8", "not found");
                return;
            }
            String ext = p.substring(p.lastIndexOf('.') + 1);
            String type = TYPES.get(ext);
            try (InputStream in = Server.class.getResourceAsStream("/web" + p)) {
                if (in == null || type == null) {
                    send(ex, 404, "text/plain; charset=utf-8", "not found");
                    return;
                }
                send(ex, 200, type, in.readAllBytes());
            }
        }
    }

    // ---------- API ----------

    private void api(HttpExchange ex) throws IOException {
        try (ex) {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            Map<String, String> q = query(ex.getRequestURI().getRawQuery());
            try {
                if (!"GET".equals(method) && !sameOrigin(ex)) {
                    sendError(ex, 403, "cross-origin request refused");
                    return;
                }
                route(ex, method, path, q);
            } catch (IllegalArgumentException e) {
                sendError(ex, 400, e.getMessage());
            } catch (IllegalStateException e) {
                sendError(ex, 409, e.getMessage());
            }
        }
    }

    private void route(HttpExchange ex, String method, String path, Map<String, String> q) throws IOException {
        String key = method + " " + path;
        switch (key) {
            case "GET /api/state" -> sendJson(ex, 200, state());

            case "GET /api/item" -> sendJson(ex, 200, itemView(q.get("code")));
            case "POST /api/item" -> {
                Map<String, Object> b = body(ex);
                String code = store.write(book -> {
                    SorItem it = buildItem(Codec.str(b, "code"), b);
                    book.addItem(it);
                    return it.code();
                });
                sendJson(ex, 200, itemView(code));
            }
            case "PUT /api/item" -> {
                Map<String, Object> b = body(ex);
                String existing = require(q, "code");
                String code = store.write(book -> {
                    SorItem it = buildItem(Codec.str(b, "code"), b);
                    book.updateItem(existing, it);
                    return it.code();
                });
                sendJson(ex, 200, itemView(code));
            }
            case "DELETE /api/item" -> {
                String code = require(q, "code");
                store.update(book -> book.removeItem(code));
                sendJson(ex, 200, Map.of("deleted", code));
            }

            case "GET /api/project" -> sendJson(ex, 200, estimateView(require(q, "id")));
            case "POST /api/project" -> {
                Map<String, Object> b = body(ex);
                String id = store.write(book -> book.createProject(Codec.str(b, "name"), Codec.str(b, "location"),
                        costIndex(b), Codec.str(b, "costIndexNote")).id());
                sendJson(ex, 200, estimateView(id));
            }
            case "PUT /api/project" -> {
                Map<String, Object> b = body(ex);
                String id = require(q, "id");
                store.update(book -> book.updateProject(id, Codec.str(b, "name"), Codec.str(b, "location"),
                        costIndex(b), Codec.str(b, "costIndexNote")));
                sendJson(ex, 200, estimateView(id));
            }
            case "DELETE /api/project" -> {
                String id = require(q, "id");
                store.update(book -> book.deleteProject(id));
                sendJson(ex, 200, Map.of("deleted", id));
            }

            case "POST /api/line" -> {
                Map<String, Object> b = body(ex);
                String id = require(q, "id");
                store.update(book -> book.addLine(id, Codec.str(b, "itemCode"), quantity(b)));
                sendJson(ex, 200, estimateView(id));
            }
            case "PUT /api/line" -> {
                Map<String, Object> b = body(ex);
                String id = require(q, "id");
                int n = lineNumber(q);
                store.update(book -> book.setLine(id, n, Codec.str(b, "itemCode"), quantity(b)));
                sendJson(ex, 200, estimateView(id));
            }
            case "DELETE /api/line" -> {
                String id = require(q, "id");
                int n = lineNumber(q);
                store.update(book -> book.removeLine(id, n));
                sendJson(ex, 200, estimateView(id));
            }

            case "GET /api/abstract.html" -> {
                String id = require(q, "id");
                String html = store.read(book -> Reports.abstractHtml(compile(book, id), today()));
                send(ex, 200, "text/html; charset=utf-8", html);
            }
            case "GET /api/abstract.csv" -> {
                String id = require(q, "id");
                String csv = store.read(book -> Reports.abstractCsv(compile(book, id)));
                attach(ex, "abstract-" + safe(id) + ".csv");
                send(ex, 200, "text/csv; charset=utf-8", csv);
            }
            case "GET /api/analysis.html" -> {
                String code = require(q, "code");
                String html = store.read(book -> Reports.analysisHtml(book.item(code), today()));
                send(ex, 200, "text/html; charset=utf-8", html);
            }
            case "GET /api/analysis.csv" -> {
                String code = require(q, "code");
                String csv = store.read(book -> Reports.analysisCsv(book.item(code)));
                attach(ex, "analysis-" + safe(code) + ".csv");
                send(ex, 200, "text/csv; charset=utf-8", csv);
            }

            default -> sendError(ex, 404, "no such endpoint: " + key);
        }
    }

    // ---------- building the domain from request bodies ----------

    private static SorItem buildItem(String code, Map<String, Object> b) {
        SorItem it = new SorItem(code);
        it.setHeader(Codec.str(b, "description"), Codec.str(b, "unit"), Codec.str(b, "hsnSac"),
                gst(b), Codec.str(b, "gstSource"), Codec.str(b, "source"),
                Codec.date(b, "effectiveDate"), Codec.bool(b, "confirmed"));
        String mode = Codec.str(b, "rateMode");
        if ("analysis".equals(mode)) {
            List<RateComponent> comps = new ArrayList<>();
            for (Object o : Codec.list(b, "analysis")) {
                Map<String, Object> cm = Codec.asMap(o);
                comps.add(new RateComponent(ComponentKind.parse(Codec.str(cm, "kind")),
                        Codec.str(cm, "description"), Codec.str(cm, "unit"),
                        Decimals.scaled(Codec.str(cm, "coefficient"), 6, "a coefficient"),
                        Money.parsePaise(Codec.str(cm, "basicRate"), "a basic rate")));
            }
            if (comps.isEmpty()) {
                throw new IllegalArgumentException("an analysis of rates needs at least one component");
            }
            it.setAnalysis(comps, Money.parseBasisPoints(blankTo(Codec.str(b, "overheadsPercent"), "0"),
                    "overheads and profit"));
        } else {
            it.setDirectRate(Money.parsePaise(Codec.str(b, "rate"), "the rate"));
        }
        return it;
    }

    private static int gst(Map<String, Object> b) {
        return Money.parseBasisPoints(blankTo(Codec.str(b, "gstPercent"), "0"), "GST");
    }

    private static int costIndex(Map<String, Object> b) {
        return Money.parseBasisPoints(blankTo(Codec.str(b, "costIndexPercent"), "100"), "the cost index");
    }

    private static BigDecimal quantity(Map<String, Object> b) {
        return Decimals.scaled(Codec.str(b, "quantity"), 3, "a quantity");
    }

    private static String blankTo(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s;
    }

    private static int lineNumber(Map<String, String> q) {
        try {
            return Integer.parseInt(require(q, "n").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("line number must be a whole number");
        }
    }

    // ---------- views ----------

    private Map<String, Object> state() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("today", today().toString());
        m.put("dataFile", store.path().toString());
        m.put("items", store.read(book -> {
            List<Object> list = new ArrayList<>();
            for (SorItem it : book.items()) {
                list.add(Codec.itemSummary(it));
            }
            return list;
        }));
        m.put("projects", store.read(book -> {
            List<Object> list = new ArrayList<>();
            for (Project p : book.projects()) {
                list.add(Codec.projectSummary(Estimate.compile(p, book::lookup, today())));
            }
            return list;
        }));
        List<Object> gst = new ArrayList<>();
        gst.add(preset(0, "Nil / exempt"));
        gst.add(preset(500, "5%"));
        gst.add(preset(1800, "18% — most works contracts, cement, steel"));
        gst.add(preset(4000, "40% — specified goods"));
        m.put("gstPresets", gst);
        List<Object> kinds = new ArrayList<>();
        for (ComponentKind k : ComponentKind.values()) {
            kinds.add(Map.of("code", k.name(), "label", k.label()));
        }
        m.put("kinds", kinds);
        m.put("units", List.of("cum", "sqm", "metre", "Rmt", "quintal", "kg", "tonne", "litre", "each", "No."));
        m.put("overheadsSuggestion", "15");
        return m;
    }

    private static Map<String, Object> preset(int bp, String label) {
        return Map.of("bp", bp, "percent", Codec.percent(bp), "label", label);
    }

    private Map<String, Object> itemView(String code) {
        return store.read(book -> Codec.itemView(book.item(code), book.projectsUsing(code)));
    }

    private Map<String, Object> estimateView(String id) {
        return store.read(book -> Codec.estimateView(compile(book, id)));
    }

    private Estimate compile(Book book, String id) {
        return Estimate.compile(book.project(id), book::lookup, today());
    }

    // ---------- plumbing ----------

    private static String require(Map<String, String> q, String name) {
        String v = q.get(name);
        if (v == null || v.isBlank()) {
            throw new IllegalArgumentException("missing " + name);
        }
        return v;
    }

    private static String safe(String s) {
        return s.replaceAll("[^A-Za-z0-9]", "");
    }

    private static void attach(HttpExchange ex, String filename) {
        ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + filename + "\"");
    }

    private static boolean sameOrigin(HttpExchange ex) {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        String host = ex.getRequestHeaders().getFirst("Host");
        if (origin == null) {
            return true;
        }
        return host != null && (origin.equals("http://" + host) || origin.equals("https://" + host));
    }

    private static Map<String, Object> body(HttpExchange ex) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX_BODY) {
                    throw new IllegalArgumentException("request body too large");
                }
            }
            String s = out.toString(StandardCharsets.UTF_8);
            return s.isBlank() ? new HashMap<>() : Json.parseObject(s);
        }
    }

    static Map<String, String> query(String raw) {
        Map<String, String> q = new HashMap<>();
        if (raw == null || raw.isEmpty()) {
            return q;
        }
        for (String part : raw.split("&")) {
            int eq = part.indexOf('=');
            String k = eq < 0 ? part : part.substring(0, eq);
            String v = eq < 0 ? "" : part.substring(eq + 1);
            q.put(URLDecoder.decode(k, StandardCharsets.UTF_8), URLDecoder.decode(v, StandardCharsets.UTF_8));
        }
        return q;
    }

    private static void sendJson(HttpExchange ex, int status, Object body) throws IOException {
        send(ex, status, "application/json; charset=utf-8", Json.write(body));
    }

    private static void sendError(HttpExchange ex, int status, String message) throws IOException {
        sendJson(ex, status, Map.of("error", message == null ? "error" : message));
    }

    private static void send(HttpExchange ex, int status, String type, String body) throws IOException {
        send(ex, status, type, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange ex, int status, String type, byte[] body) throws IOException {
        var h = ex.getResponseHeaders();
        h.set("Content-Type", type);
        h.set("X-Content-Type-Options", "nosniff");
        h.set("Referrer-Policy", "no-referrer");
        h.set("Cache-Control", "no-store");
        h.set("X-Frame-Options", "DENY");
        boolean head = "HEAD".equals(ex.getRequestMethod());
        ex.sendResponseHeaders(status, head ? -1 : body.length);
        if (!head) {
            try (OutputStream out = ex.getResponseBody()) {
                out.write(body);
            }
        }
    }
}

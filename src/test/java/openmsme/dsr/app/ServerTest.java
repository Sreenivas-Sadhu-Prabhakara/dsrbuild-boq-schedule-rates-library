package openmsme.dsr.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The API end to end: a realistic BOQ priced and exported, and the trust-boundary guards. */
class ServerTest {

    private Server server;
    private String base;
    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void setUp(@TempDir Path dir) throws IOException {
        Clock clock = Clock.fixed(Instant.parse("2026-12-29T00:00:00Z"), ZoneOffset.UTC);
        Store store = Store.open(dir.resolve("data.json"));
        server = new Server(store, clock, new InetSocketAddress("127.0.0.1", 0));
        server.start();
        base = "http://127.0.0.1:" + server.address().getPort();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private HttpResponse<String> send(String method, String path, String body, String origin) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path));
        if (origin != null) {
            b.header("Origin", origin);
        }
        b.header("Content-Type", "application/json");
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private Map<String, Object> json(HttpResponse<String> r) {
        return Json.parseObject(r.body());
    }

    @Test
    void pricesARealBoqAndExportsIt() throws Exception {
        HttpResponse<String> item = send("POST", "/api/item",
                "{\"code\":\"2.5.1\",\"description\":\"RCC M20\",\"unit\":\"cum\",\"rate\":\"450.50\","
                        + "\"gstPercent\":\"18\",\"gstSource\":\"Notn 15/2025\",\"source\":\"DSR 2023\","
                        + "\"confirmed\":true,\"rateMode\":\"direct\"}", base);
        assertEquals(200, item.statusCode());

        HttpResponse<String> proj = send("POST", "/api/project",
                "{\"name\":\"Clinic\",\"location\":\"Delhi\"}", base); // no premium, index defaults to 100%
        assertEquals(200, proj.statusCode());
        @SuppressWarnings("unchecked")
        String id = (String) ((Map<String, Object>) json(proj).get("project")).get("id");

        HttpResponse<String> line = send("POST", "/api/line?id=" + id,
                "{\"itemCode\":\"2.5.1\",\"quantity\":\"10.5\"}", base);
        assertEquals(200, line.statusCode());
        Map<String, Object> est = json(line);
        // 450.50 * 10.5 = 4730.25; +18% GST = 5581.70 (85144.5 -> 85145 paise, half-up)
        assertEquals("5,581.70", est.get("grandTotal"));
        assertEquals(Boolean.FALSE, est.get("draft")); // confirmed rate, no premium

        HttpResponse<String> csv = send("GET", "/api/abstract.csv?id=" + id, null, null);
        assertEquals(200, csv.statusCode());
        assertTrue(csv.body().contains("5581.70"), csv.body());
    }

    @Test
    void anUnconfirmedRateMakesTheEstimateDraft() throws Exception {
        send("POST", "/api/item",
                "{\"code\":\"X\",\"description\":\"d\",\"unit\":\"cum\",\"rate\":\"100\","
                        + "\"gstPercent\":\"18\",\"confirmed\":false,\"rateMode\":\"direct\"}", base);
        String id = (String) ((Map<?, ?>) json(send("POST", "/api/project",
                "{\"name\":\"E\"}", base)).get("project")).get("id");
        Map<String, Object> est = json(send("POST", "/api/line?id=" + id,
                "{\"itemCode\":\"X\",\"quantity\":\"1\"}", base));
        assertEquals(Boolean.TRUE, est.get("draft"));
    }

    @Test
    void crossOriginWritesAreRefused() throws Exception {
        HttpResponse<String> r = send("POST", "/api/item",
                "{\"code\":\"A\",\"unit\":\"cum\",\"description\":\"d\",\"rate\":\"1\",\"rateMode\":\"direct\"}",
                "http://evil.example");
        assertEquals(403, r.statusCode());
    }

    @Test
    void aDuplicateCodeIsRejectedWithConflict() throws Exception {
        String b = "{\"code\":\"A\",\"description\":\"d\",\"unit\":\"cum\",\"rate\":\"1\",\"rateMode\":\"direct\"}";
        assertEquals(200, send("POST", "/api/item", b, base).statusCode());
        assertEquals(409, send("POST", "/api/item", b, base).statusCode());
    }

    @Test
    void aBadNumberIsRejectedWithFourHundred() throws Exception {
        HttpResponse<String> r = send("POST", "/api/item",
                "{\"code\":\"A\",\"description\":\"d\",\"unit\":\"cum\",\"rate\":\"1,5\",\"rateMode\":\"direct\"}", base);
        assertEquals(400, r.statusCode());
        assertTrue(r.body().contains("1,5"), r.body());
    }
}

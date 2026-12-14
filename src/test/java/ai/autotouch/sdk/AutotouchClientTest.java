package ai.autotouch.sdk;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutotouchClientTest {

    private static final String TEST_API_KEY = "at_test_key_12345";

    private HttpServer server;
    private String baseUrl;
    private AutotouchClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/api";
        client = AutotouchClient.builder()
                .apiKey(TEST_API_KEY)
                .baseUrl(baseUrl)
                .timeout(Duration.ofSeconds(10))
                .build();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void checkAuthSendsHeadersAndParsesResponse() {
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> authHeader = new AtomicReference<>();
        AtomicReference<String> acceptHeader = new AtomicReference<>();
        AtomicReference<String> contentTypeHeader = new AtomicReference<>();
        AtomicReference<String> userAgentHeader = new AtomicReference<>();

        server.createContext("/api/auth/check", exchange -> {
            method.set(exchange.getRequestMethod());
            Headers headers = exchange.getRequestHeaders();
            authHeader.set(headers.getFirst("Authorization"));
            acceptHeader.set(headers.getFirst("Accept"));
            contentTypeHeader.set(headers.getFirst("Content-Type"));
            userAgentHeader.set(headers.getFirst("User-Agent"));
            respondJson(exchange, 200,
                    "{\"ok\":true,\"email\":\"rep@acme.com\",\"granted_scopes\":[\"leads:read\",\"leads:write\"]}");
        });

        Map<String, Object> result = client.checkAuth();

        assertEquals("GET", method.get());
        assertEquals("Bearer " + TEST_API_KEY, authHeader.get());
        assertEquals("application/json", acceptHeader.get());
        assertEquals("application/json", contentTypeHeader.get());
        assertEquals(AutotouchClient.DEFAULT_USER_AGENT, userAgentHeader.get());
        assertEquals(Boolean.TRUE, result.get("ok"));
        assertEquals("rep@acme.com", result.get("email"));
        assertEquals(Arrays.asList("leads:read", "leads:write"), result.get("granted_scopes"));
    }

    @Test
    void leadCrudAndContactChannels() {
        AtomicReference<String> createMethod = new AtomicReference<>();
        AtomicReference<String> createBody = new AtomicReference<>();
        AtomicReference<String> getMethod = new AtomicReference<>();
        AtomicReference<String> updateMethod = new AtomicReference<>();
        AtomicReference<String> updateBody = new AtomicReference<>();
        AtomicReference<String> channelMethod = new AtomicReference<>();
        AtomicReference<String> channelBody = new AtomicReference<>();

        server.createContext("/api/leads/", exchange -> {
            String path = exchange.getRequestURI().getRawPath();
            String reqMethod = exchange.getRequestMethod();
            String reqBody = readBody(exchange);

            if ("/api/leads/".equals(path) && "POST".equals(reqMethod)) {
                createMethod.set(reqMethod);
                createBody.set(reqBody);
                respondJson(exchange, 201, "{\"id\":\"lead_1\",\"email\":\"alex@acme.com\",\"title\":\"VP of Sales\"}");
            } else if ("/api/leads/lead_1".equals(path) && "GET".equals(reqMethod)) {
                getMethod.set(reqMethod);
                respondJson(exchange, 200, "{\"id\":\"lead_1\",\"email\":\"alex@acme.com\"}");
            } else if ("/api/leads/lead_1".equals(path) && "PUT".equals(reqMethod)) {
                updateMethod.set(reqMethod);
                updateBody.set(reqBody);
                respondJson(exchange, 200, "{\"id\":\"lead_1\",\"title\":\"SVP of Sales\"}");
            } else if ("/api/leads/lead_1/contact-channels".equals(path) && "POST".equals(reqMethod)) {
                channelMethod.set(reqMethod);
                channelBody.set(reqBody);
                respondJson(exchange, 200, "{\"lead\":{\"id\":\"lead_1\"}}");
            } else {
                respondJson(exchange, 404, "{\"detail\":\"Unexpected route: " + reqMethod + " " + path + "\"}");
            }
        });

        Map<String, Object> createPayload = new LinkedHashMap<>();
        createPayload.put("email", "alex@acme.com");
        createPayload.put("first_name", "Alex");
        createPayload.put("last_name", "Rivera");
        createPayload.put("title", "VP of Sales");
        Map<String, Object> created = client.createLead(createPayload);
        assertEquals("POST", createMethod.get());
        assertEquals("lead_1", created.get("id"));
        assertEquals("alex@acme.com", JsonCodec.parseObject(createBody.get()).get("email"));

        Map<String, Object> fetched = client.getLead("lead_1");
        assertEquals("GET", getMethod.get());
        assertEquals("lead_1", fetched.get("id"));

        Map<String, Object> updatePayload = new LinkedHashMap<>();
        updatePayload.put("title", "SVP of Sales");
        updatePayload.put("lead_status", "qualified");
        Map<String, Object> updated = client.updateLead("lead_1", updatePayload);
        assertEquals("PUT", updateMethod.get());
        assertEquals("SVP of Sales", updated.get("title"));
        Map<String, Object> parsedUpdate = JsonCodec.parseObject(updateBody.get());
        assertEquals("SVP of Sales", parsedUpdate.get("title"));
        assertEquals("qualified", parsedUpdate.get("lead_status"));

        Map<String, Object> channelResp = client.addLeadContactChannel(
                "lead_1",
                Collections.singletonList("alex.rivera@acme.com"),
                Collections.singletonList("+14155550199"));
        assertEquals("POST", channelMethod.get());
        Map<String, Object> parsedChannel = JsonCodec.parseObject(channelBody.get());
        assertEquals(Collections.singletonList("alex.rivera@acme.com"), parsedChannel.get("emails"));
        assertEquals(Collections.singletonList("+14155550199"), parsedChannel.get("phones"));
        assertTrue(channelResp.containsKey("lead"));
    }

    @Test
    void queryAndCanonicalDeleteLeads() {
        AtomicReference<String> queryBody = new AtomicReference<>();
        AtomicReference<String> deleteBody = new AtomicReference<>();

        server.createContext("/api/leads/query", exchange -> {
            queryBody.set(readBody(exchange));
            respondJson(exchange, 200, "{\"leads\":[{\"id\":\"lead_1\"}],\"has_more\":false}");
        });

        server.createContext("/api/leads/delete", exchange -> {
            deleteBody.set(readBody(exchange));
            respondJson(exchange, 200, "{\"success\":true,\"deleted_count\":2}");
        });

        Map<String, Object> query = new LinkedHashMap<>();
        query.put("search", "acme.com");
        query.put("pagination", Collections.singletonMap("limit", 10));
        Map<String, Object> page = client.queryLeads(query);
        assertEquals(Boolean.FALSE, page.get("has_more"));
        assertEquals("acme.com", JsonCodec.parseObject(queryBody.get()).get("search"));

        Map<String, Object> defaultPage = client.queryLeads();
        assertTrue(defaultPage.containsKey("leads"));
        Map<String, Object> defaultQuery = JsonCodec.parseObject(queryBody.get());
        assertEquals(25L, ((Map<?, ?>) defaultQuery.get("pagination")).get("limit"));

        Map<String, Object> deleteResp = client.deleteLeads(Arrays.asList("lead_1", " lead_2 "));
        assertEquals(Boolean.TRUE, deleteResp.get("success"));
        assertEquals(
                "{\"selection\":{\"mode\":\"ids\",\"ids\":[\"lead_1\",\"lead_2\"]}}",
                deleteBody.get());
    }

    @Test
    void companyCrudQueryAndCanonicalDelete() {
        AtomicReference<String> createBody = new AtomicReference<>();
        AtomicReference<String> patchMethod = new AtomicReference<>();
        AtomicReference<String> patchBody = new AtomicReference<>();
        AtomicReference<String> queryBody = new AtomicReference<>();
        AtomicReference<String> deleteBody = new AtomicReference<>();

        server.createContext("/api/companies/", exchange -> {
            String path = exchange.getRequestURI().getRawPath();
            String reqMethod = exchange.getRequestMethod();
            String reqBody = readBody(exchange);

            if ("/api/companies/".equals(path) && "POST".equals(reqMethod)) {
                createBody.set(reqBody);
                respondJson(exchange, 201, "{\"id\":\"comp_1\",\"name\":\"Acme Corp\",\"employee_count\":\"120\"}");
            } else if ("/api/companies/comp_1".equals(path) && "GET".equals(reqMethod)) {
                respondJson(exchange, 200, "{\"id\":\"comp_1\",\"name\":\"Acme Corp\",\"domain\":\"acme.com\"}");
            } else if ("/api/companies/comp_1".equals(path) && "PATCH".equals(reqMethod)) {
                patchMethod.set(reqMethod);
                patchBody.set(reqBody);
                respondJson(exchange, 200, "{\"id\":\"comp_1\",\"industry\":\"B2B SaaS\"}");
            } else if ("/api/companies/query".equals(path) && "POST".equals(reqMethod)) {
                queryBody.set(reqBody);
                respondJson(exchange, 200, "{\"companies\":[{\"id\":\"comp_1\"}],\"has_more\":false}");
            } else if ("/api/companies/delete".equals(path) && "POST".equals(reqMethod)) {
                deleteBody.set(reqBody);
                respondJson(exchange, 200, "{\"success\":true,\"deleted_count\":1}");
            } else {
                respondJson(exchange, 404, "{\"detail\":\"Unexpected route\"}");
            }
        });

        // Passing numeric employee_count is coerced to string as required by the API
        Map<String, Object> createPayload = new LinkedHashMap<>();
        createPayload.put("name", "Acme Corp");
        createPayload.put("domain", "acme.com");
        createPayload.put("employee_count", 120);
        Map<String, Object> created = client.createCompany(createPayload);
        assertEquals("comp_1", created.get("id"));
        assertEquals("120", JsonCodec.parseObject(createBody.get()).get("employee_count"));

        Map<String, Object> fetched = client.getCompany("comp_1");
        assertEquals("acme.com", fetched.get("domain"));

        // Passing domain in updateCompany is automatically omitted
        Map<String, Object> patchPayload = new LinkedHashMap<>();
        patchPayload.put("domain", "ignored.example");
        patchPayload.put("industry", "B2B SaaS");
        patchPayload.put("employee_count", "150");
        Map<String, Object> updated = client.updateCompany("comp_1", patchPayload);
        assertEquals("PATCH", patchMethod.get());
        assertEquals("B2B SaaS", updated.get("industry"));
        Map<String, Object> parsedPatch = JsonCodec.parseObject(patchBody.get());
        assertFalse(parsedPatch.containsKey("domain"));
        assertEquals("B2B SaaS", parsedPatch.get("industry"));
        assertEquals("150", parsedPatch.get("employee_count"));

        Map<String, Object> queried = client.queryCompanies();
        assertTrue(queried.containsKey("companies"));
        Map<String, Object> parsedDefaultQuery = JsonCodec.parseObject(queryBody.get());
        assertEquals(Boolean.FALSE, parsedDefaultQuery.get("qualified_only"));
        assertEquals(25L, parsedDefaultQuery.get("limit"));

        Map<String, Object> deleted = client.deleteCompanies(Collections.singletonList("comp_1"));
        assertEquals(Boolean.TRUE, deleted.get("success"));
        assertEquals(
                "{\"selection\":{\"mode\":\"ids\",\"ids\":[\"comp_1\"]}}",
                deleteBody.get());
    }

    @Test
    void encodesPathSegmentsInGetRequests() {
        AtomicReference<String> rawPath = new AtomicReference<>();
        server.createContext("/api/leads/", exchange -> {
            rawPath.set(exchange.getRequestURI().getRawPath());
            respondJson(exchange, 200, "{\"id\":\"lead 1/2\"}");
        });

        client.getLead("lead 1/2");
        assertEquals("/api/leads/lead%201%2F2", rawPath.get());
    }

    @Test
    void handlesHttpErrorStatusesAndMetadata() {
        server.createContext("/api/auth/check", exchange -> {
            exchange.getResponseHeaders().set("X-Request-Id", "req_abc123");
            respondJson(exchange, 401, "{\"detail\":\"Invalid API key\"}");
        });

        AutotouchException authEx = assertThrows(AutotouchException.class, () -> client.checkAuth());
        assertEquals(401, authEx.getStatusCode());
        assertEquals("Invalid API key", authEx.getMessage());
        assertEquals("{\"detail\":\"Invalid API key\"}", authEx.getResponseBody());
        assertEquals("req_abc123", authEx.getRequestId());
        assertTrue(authEx.isAuthError());
        assertFalse(authEx.isNotFound());
        assertFalse(authEx.isRateLimited());

        server.createContext("/api/leads/missing", exchange ->
                respondJson(exchange, 404, "{\"message\":\"Lead not found\"}"));
        AutotouchException notFoundEx = assertThrows(AutotouchException.class, () -> client.getLead("missing"));
        assertEquals(404, notFoundEx.getStatusCode());
        assertEquals("Lead not found", notFoundEx.getMessage());
        assertTrue(notFoundEx.isNotFound());

        server.createContext("/api/leads/query", exchange ->
                respondJson(exchange, 429, "{\"error\":\"Rate limit exceeded\"}"));
        AutotouchException rateLimitEx = assertThrows(AutotouchException.class, () -> client.queryLeads());
        assertEquals(429, rateLimitEx.getStatusCode());
        assertEquals("Rate limit exceeded", rateLimitEx.getMessage());
        assertTrue(rateLimitEx.isRateLimited());

        server.createContext("/api/companies/", exchange ->
                respondJson(exchange, 422,
                        "{\"detail\":[{\"loc\":[\"body\",\"employee_count\"],\"msg\":\"Input should be a valid string\"}]}"));
        AutotouchException validationEx = assertThrows(
                AutotouchException.class,
                () -> client.createCompany(Collections.singletonMap("name", "Acme")));
        assertEquals(422, validationEx.getStatusCode());
        assertEquals("Input should be a valid string", validationEx.getMessage());

        server.createContext("/api/companies/broken", exchange -> {
            byte[] bytes = "upstream gateway error".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/plain");
            exchange.sendResponseHeaders(502, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        AutotouchException gatewayEx = assertThrows(AutotouchException.class, () -> client.getCompany("broken"));
        assertEquals(502, gatewayEx.getStatusCode());
        assertEquals("HTTP 502: upstream gateway error", gatewayEx.getMessage());
        assertEquals("upstream gateway error", gatewayEx.getResponseBody());
        assertNull(gatewayEx.getRequestId());
    }

    @Test
    void handles204NoContentResponse() {
        server.createContext("/api/leads/delete", exchange -> {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });

        Map<String, Object> result = client.deleteLeads(Collections.singletonList("lead_1"));
        assertTrue(result.isEmpty());
    }

    @Test
    void supportsConstructorsCustomHttpClientAndValidatesArguments() {
        HttpClient customHttp = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        AutotouchClient constructed = new AutotouchClient(TEST_API_KEY, baseUrl + "///", customHttp);
        assertEquals(baseUrl, constructed.getBaseUrl());
        assertEquals(AutotouchClient.DEFAULT_TIMEOUT, constructed.getTimeout());

        assertThrows(IllegalArgumentException.class, () -> new AutotouchClient(null));
        assertThrows(IllegalArgumentException.class, () -> new AutotouchClient("   "));
        assertThrows(IllegalArgumentException.class, () -> client.getLead(" "));
        assertThrows(IllegalArgumentException.class, () -> client.deleteLeads(Collections.emptyList()));
        assertThrows(IllegalArgumentException.class, () -> client.deleteCompanies(Arrays.asList("comp_1", " ")));
        assertThrows(IllegalArgumentException.class, () -> client.addLeadContactChannel("lead_1", null, null));
        assertThrows(IllegalArgumentException.class, () -> client.createLead(null));
        assertThrows(IllegalArgumentException.class, () -> client.updateCompany("comp_1", null));
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void respondJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}

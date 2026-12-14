package ai.autotouch.sdk;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Official Java and Kotlin client for the Autotouch AI REST API.
 *
 * <p>Built directly on Java 11's {@link HttpClient} with zero external runtime dependencies.
 * Instances are immutable and thread-safe, and can be shared across threads.
 *
 * <pre>{@code
 * AutotouchClient client = AutotouchClient.builder()
 *         .apiKey(System.getenv("AUTOTOUCH_API_KEY"))
 *         .build();
 *
 * Map<String, Object> auth = client.checkAuth();
 * }</pre>
 */
public class AutotouchClient {

    /** Default Autotouch REST API base URL. */
    public static final String DEFAULT_BASE_URL = "https://app.autotouch.ai/api";

    /** Default request and connection timeout. */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);

    /** Current SDK version string. */
    public static final String SDK_VERSION = "0.1.0";

    /** Default {@code User-Agent} header sent with requests. */
    public static final String DEFAULT_USER_AGENT = "autotouch-java/" + SDK_VERSION;

    private final String apiKey;
    private final String baseUrl;
    private final HttpClient httpClient;
    private final Duration timeout;
    private final String userAgent;

    /**
     * Creates a client using the default Autotouch API base URL and default {@link HttpClient}.
     *
     * @param apiKey Autotouch Developer API key
     * @throws IllegalArgumentException if {@code apiKey} is null or blank
     */
    public AutotouchClient(String apiKey) {
        this(apiKey, DEFAULT_BASE_URL, null);
    }

    /**
     * Creates a client with a custom base URL and default {@link HttpClient}.
     *
     * @param apiKey  Autotouch Developer API key
     * @param baseUrl API base URL (for example {@code https://app.autotouch.ai/api})
     * @throws IllegalArgumentException if {@code apiKey} or {@code baseUrl} is null or blank
     */
    public AutotouchClient(String apiKey, String baseUrl) {
        this(apiKey, baseUrl, null);
    }

    /**
     * Creates a client with a custom base URL and optional custom {@link HttpClient}.
     *
     * @param apiKey     Autotouch Developer API key
     * @param baseUrl    API base URL, or {@code null} to use {@link #DEFAULT_BASE_URL}
     * @param httpClient custom {@link HttpClient}, or {@code null} to create a default client
     * @throws IllegalArgumentException if {@code apiKey} is null or blank
     */
    public AutotouchClient(String apiKey, String baseUrl, HttpClient httpClient) {
        this(apiKey, baseUrl, httpClient, DEFAULT_TIMEOUT, DEFAULT_USER_AGENT);
    }

    private AutotouchClient(
            String apiKey,
            String baseUrl,
            HttpClient httpClient,
            Duration timeout,
            String userAgent) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("apiKey must not be blank");
        }
        String resolvedBaseUrl = (baseUrl == null || baseUrl.isBlank()) ? DEFAULT_BASE_URL : baseUrl.trim();
        this.baseUrl = stripTrailingSlashes(resolvedBaseUrl);
        if (this.baseUrl.isEmpty()) {
            throw new IllegalArgumentException("baseUrl must not be empty");
        }
        this.timeout = (timeout == null) ? DEFAULT_TIMEOUT : timeout;
        if (this.timeout.isZero() || this.timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        this.apiKey = apiKey.trim();
        this.httpClient = (httpClient != null)
                ? httpClient
                : HttpClient.newBuilder().connectTimeout(this.timeout).build();
        this.userAgent = (userAgent == null || userAgent.isBlank()) ? DEFAULT_USER_AGENT : userAgent.trim();
    }

    /**
     * Creates a client configured from the {@code AUTOTOUCH_API_KEY} environment variable.
     *
     * <p>If {@code AUTOTOUCH_BASE_URL} is set and non-blank, it overrides {@link #DEFAULT_BASE_URL}.
     *
     * @return configured {@link AutotouchClient}
     * @throws IllegalArgumentException if {@code AUTOTOUCH_API_KEY} is missing or blank
     */
    public static AutotouchClient fromEnv() {
        String key = System.getenv("AUTOTOUCH_API_KEY");
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("AUTOTOUCH_API_KEY environment variable is not set");
        }
        String envBaseUrl = System.getenv("AUTOTOUCH_BASE_URL");
        return builder()
                .apiKey(key)
                .baseUrl((envBaseUrl != null && !envBaseUrl.isBlank()) ? envBaseUrl : DEFAULT_BASE_URL)
                .build();
    }

    /**
     * Returns a new {@link Builder} for constructing an {@link AutotouchClient}.
     *
     * @return client builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns the normalized API base URL used by this client.
     *
     * @return API base URL without trailing slash
     */
    public String getBaseUrl() {
        return baseUrl;
    }

    /**
     * Returns the per-request timeout configured on this client.
     *
     * @return request timeout
     */
    public Duration getTimeout() {
        return timeout;
    }

    /**
     * Verifies credentials and inspects granted API key scopes via {@code GET /auth/check}.
     *
     * @return parsed JSON response map containing user, organization, and granted scopes
     * @throws AutotouchException if the request fails or returns a non-2xx status
     */
    public Map<String, Object> checkAuth() {
        return sendRequest("GET", "/auth/check", null);
    }

    /**
     * Creates a new lead via {@code POST /leads/}.
     *
     * @param lead lead fields (for example {@code email}, {@code first_name}, {@code last_name},
     *             {@code title}, {@code company_name}, {@code company_domain}, {@code lead_status})
     * @return created lead record
     * @throws IllegalArgumentException if {@code lead} is null
     * @throws AutotouchException       if the request fails or returns a non-2xx status
     */
    public Map<String, Object> createLead(Map<String, Object> lead) {
        if (lead == null) {
            throw new IllegalArgumentException("lead payload must not be null");
        }
        return sendRequest("POST", "/leads/", lead);
    }

    /**
     * Retrieves a single lead by ID via {@code GET /leads/{id}}.
     *
     * @param id lead identifier
     * @return lead record
     * @throws IllegalArgumentException if {@code id} is null or blank
     * @throws AutotouchException       if the request fails or returns a non-2xx status
     */
    public Map<String, Object> getLead(String id) {
        String leadId = requireId(id, "id");
        return sendRequest("GET", "/leads/" + encodePathSegment(leadId), null);
    }

    /**
     * Updates scalar profile fields on an existing lead via {@code PUT /leads/{id}}.
     *
     * <p>Use this endpoint for scalar profile fields only (such as {@code first_name},
     * {@code last_name}, {@code title}, {@code company_name}, {@code company_domain},
     * {@code linkedin_url}, {@code city}, {@code state}, {@code country}, {@code location},
     * {@code lead_status}, and {@code notes}). To add email addresses or phone numbers to an
     * existing lead, call {@link #addLeadContactChannel(String, Map)} or
     * {@link #addLeadContactChannel(String, List, List)}.
     *
     * @param id     lead identifier
     * @param fields scalar profile fields to update
     * @return updated lead record
     * @throws IllegalArgumentException if {@code id} is blank or {@code fields} is null
     * @throws AutotouchException       if the request fails or returns a non-2xx status
     */
    public Map<String, Object> updateLead(String id, Map<String, Object> fields) {
        String leadId = requireId(id, "id");
        if (fields == null) {
            throw new IllegalArgumentException("fields payload must not be null");
        }
        return sendRequest("PUT", "/leads/" + encodePathSegment(leadId), fields);
    }

    /**
     * Merges email or phone contact channels onto an existing lead via
     * {@code POST /leads/{id}/contact-channels}.
     *
     * @param id       lead identifier
     * @param channels payload containing {@code emails} and/or {@code phones}
     * @return API response payload
     * @throws IllegalArgumentException if {@code id} is blank or {@code channels} is null or empty
     * @throws AutotouchException       if the request fails or returns a non-2xx status
     */
    public Map<String, Object> addLeadContactChannel(String id, Map<String, Object> channels) {
        String leadId = requireId(id, "id");
        if (channels == null || channels.isEmpty()) {
            throw new IllegalArgumentException("channels payload must not be null or empty");
        }
        return sendRequest("POST", "/leads/" + encodePathSegment(leadId) + "/contact-channels", channels);
    }

    /**
     * Convenience overload to merge email addresses and/or phone numbers onto an existing lead
     * via {@code POST /leads/{id}/contact-channels}.
     *
     * @param id     lead identifier
     * @param emails email addresses to merge, or {@code null}/empty
     * @param phones phone numbers to merge, or {@code null}/empty
     * @return API response payload
     * @throws IllegalArgumentException if {@code id} is blank or neither emails nor phones are provided
     * @throws AutotouchException       if the request fails or returns a non-2xx status
     */
    public Map<String, Object> addLeadContactChannel(String id, List<String> emails, List<String> phones) {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (emails != null && !emails.isEmpty()) {
            payload.put("emails", new ArrayList<>(emails));
        }
        if (phones != null && !phones.isEmpty()) {
            payload.put("phones", new ArrayList<>(phones));
        }
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("provide at least one email or phone contact channel");
        }
        return addLeadContactChannel(id, payload);
    }

    /**
     * Searches, filters, and paginates leads via {@code POST /leads/query}.
     *
     * @param query query parameters (for example {@code search}, {@code filter}, {@code sort},
     *              {@code pagination}), or {@code null} for default pagination
     * @return query response page containing {@code leads}, {@code has_more}, and {@code next_cursor}
     * @throws AutotouchException if the request fails or returns a non-2xx status
     */
    public Map<String, Object> queryLeads(Map<String, Object> query) {
        Map<String, Object> payload = (query != null)
                ? query
                : Collections.singletonMap("pagination", Collections.singletonMap("limit", 25));
        return sendRequest("POST", "/leads/query", payload);
    }

    /**
     * Queries leads with default pagination ({@code limit: 25}) via {@code POST /leads/query}.
     *
     * @return query response page
     * @throws AutotouchException if the request fails or returns a non-2xx status
     */
    public Map<String, Object> queryLeads() {
        return queryLeads(null);
    }

    /**
     * Deletes one or more leads by ID via {@code POST /leads/delete} using the canonical
     * selection payload {@code {"selection":{"mode":"ids","ids":[...]}}}.
     *
     * @param ids non-empty list of lead IDs to delete
     * @return deletion response payload
     * @throws IllegalArgumentException if {@code ids} is null, empty, or contains blank IDs
     * @throws AutotouchException       if the request fails or returns a non-2xx status
     */
    public Map<String, Object> deleteLeads(List<String> ids) {
        Map<String, Object> payload = buildCanonicalDeletePayload(ids, "ids");
        return sendRequest("POST", "/leads/delete", payload);
    }

    /**
     * Creates a new company via {@code POST /companies/}.
     *
     * <p>The Autotouch REST API expects {@code employee_count} as a string. If a {@link Number}
     * is supplied for {@code employee_count}, it is automatically converted to its string form.
     *
     * @param company company fields (for example {@code name}, {@code domain}, {@code industry},
     *                {@code employee_count}, {@code city}, {@code country})
     * @return created company record
     * @throws IllegalArgumentException if {@code company} is null
     * @throws AutotouchException       if the request fails or returns a non-2xx status
     */
    public Map<String, Object> createCompany(Map<String, Object> company) {
        if (company == null) {
            throw new IllegalArgumentException("company payload must not be null");
        }
        Map<String, Object> payload = normalizeCompanyPayload(company, false);
        return sendRequest("POST", "/companies/", payload);
    }

    /**
     * Retrieves a single company by ID via {@code GET /companies/{id}}.
     *
     * @param id company identifier
     * @return company record
     * @throws IllegalArgumentException if {@code id} is null or blank
     * @throws AutotouchException       if the request fails or returns a non-2xx status
     */
    public Map<String, Object> getCompany(String id) {
        String companyId = requireId(id, "id");
        return sendRequest("GET", "/companies/" + encodePathSegment(companyId), null);
    }

    /**
     * Updates mutable fields on an existing company via {@code PATCH /companies/{id}}.
     *
     * <p>Company {@code domain} is immutable on update and is automatically omitted if present in
     * {@code fields}. If {@code employee_count} is supplied as a {@link Number}, it is converted
     * to a string.
     *
     * @param id     company identifier
     * @param fields mutable company fields to update
     * @return updated company record
     * @throws IllegalArgumentException if {@code id} is blank or {@code fields} is null
     * @throws AutotouchException       if the request fails or returns a non-2xx status
     */
    public Map<String, Object> updateCompany(String id, Map<String, Object> fields) {
        String companyId = requireId(id, "id");
        if (fields == null) {
            throw new IllegalArgumentException("fields payload must not be null");
        }
        Map<String, Object> payload = normalizeCompanyPayload(fields, true);
        return sendRequest("PATCH", "/companies/" + encodePathSegment(companyId), payload);
    }

    /**
     * Searches, filters, and paginates companies via {@code POST /companies/query}.
     *
     * @param query query parameters (for example {@code search}, {@code qualified_only},
     *              {@code filter}, {@code limit}, {@code cursor}), or {@code null} for defaults
     * @return query response page containing {@code companies}, {@code has_more}, and {@code next_cursor}
     * @throws AutotouchException if the request fails or returns a non-2xx status
     */
    public Map<String, Object> queryCompanies(Map<String, Object> query) {
        Map<String, Object> payload;
        if (query != null) {
            payload = query;
        } else {
            Map<String, Object> defaults = new LinkedHashMap<>();
            defaults.put("qualified_only", false);
            defaults.put("limit", 25);
            payload = defaults;
        }
        return sendRequest("POST", "/companies/query", payload);
    }

    /**
     * Queries companies with default parameters ({@code qualified_only: false}, {@code limit: 25})
     * via {@code POST /companies/query}.
     *
     * @return query response page
     * @throws AutotouchException if the request fails or returns a non-2xx status
     */
    public Map<String, Object> queryCompanies() {
        return queryCompanies(null);
    }

    /**
     * Deletes one or more companies by ID via {@code POST /companies/delete} using the canonical
     * selection payload {@code {"selection":{"mode":"ids","ids":[...]}}}.
     *
     * @param ids non-empty list of company IDs to delete
     * @return deletion response payload
     * @throws IllegalArgumentException if {@code ids} is null, empty, or contains blank IDs
     * @throws AutotouchException       if the request fails or returns a non-2xx status
     */
    public Map<String, Object> deleteCompanies(List<String> ids) {
        Map<String, Object> payload = buildCanonicalDeletePayload(ids, "ids");
        return sendRequest("POST", "/companies/delete", payload);
    }

    private Map<String, Object> sendRequest(String method, String path, Object body) {
        URI uri = URI.create(baseUrl + path);
        HttpRequest.BodyPublisher bodyPublisher = (body == null)
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(JsonCodec.toJson(body), StandardCharsets.UTF_8);

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("Authorization", "Bearer " + apiKey)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("User-Agent", userAgent)
                .method(method, bodyPublisher)
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AutotouchException(0, null, "Autotouch API request interrupted: " + ex.getMessage(), ex);
        } catch (IOException ex) {
            throw new AutotouchException(0, null, "Autotouch API request failed: " + ex.getMessage(), ex);
        }

        int statusCode = response.statusCode();
        String responseBody = response.body();
        String requestId = response.headers().firstValue("x-request-id").orElse(null);

        if (statusCode < 200 || statusCode >= 300) {
            String message = extractErrorMessage(statusCode, responseBody);
            throw new AutotouchException(statusCode, responseBody, message, requestId);
        }

        if (statusCode == 204 || responseBody == null || responseBody.isBlank()) {
            return Collections.emptyMap();
        }

        try {
            return JsonCodec.parseObject(responseBody);
        } catch (IllegalArgumentException ex) {
            throw new AutotouchException(
                    statusCode,
                    responseBody,
                    "Failed to parse Autotouch API response JSON: " + ex.getMessage(),
                    requestId,
                    ex);
        }
    }

    private static Map<String, Object> normalizeCompanyPayload(Map<String, Object> source, boolean omitDomain) {
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            String key = entry.getKey();
            if (omitDomain && "domain".equals(key)) {
                continue;
            }
            Object value = entry.getValue();
            if ("employee_count".equals(key) && value instanceof Number) {
                copy.put(key, value.toString());
            } else {
                copy.put(key, value);
            }
        }
        return copy;
    }

    private static Map<String, Object> buildCanonicalDeletePayload(List<String> ids, String paramName) {
        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException(paramName + " must not be null or empty");
        }
        List<String> normalized = new ArrayList<>(ids.size());
        for (String id : ids) {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException(paramName + " must not contain null or blank entries");
            }
            normalized.add(id.trim());
        }
        Map<String, Object> selection = new LinkedHashMap<>();
        selection.put("mode", "ids");
        selection.put("ids", normalized);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("selection", selection);
        return payload;
    }

    private static String extractErrorMessage(int statusCode, String responseBody) {
        if (responseBody != null && !responseBody.isBlank()) {
            try {
                Object parsed = JsonCodec.parse(responseBody);
                if (parsed instanceof Map<?, ?>) {
                    Map<?, ?> map = (Map<?, ?>) parsed;
                    for (String key : new String[]{"detail", "message", "error"}) {
                        Object val = map.get(key);
                        if (val instanceof String && !((String) val).isBlank()) {
                            return (String) val;
                        }
                        if (val instanceof List<?> && !((List<?>) val).isEmpty()) {
                            return formatDetailList((List<?>) val);
                        }
                    }
                }
            } catch (IllegalArgumentException ignored) {
                // Fall through to plain-text or status fallback
            }
            String trimmed = responseBody.trim();
            if (!trimmed.isEmpty() && trimmed.length() <= 300) {
                return "HTTP " + statusCode + ": " + trimmed;
            }
        }
        return "Autotouch API returned HTTP " + statusCode;
    }

    private static String formatDetailList(List<?> details) {
        List<String> parts = new ArrayList<>();
        for (Object item : details) {
            if (item instanceof Map<?, ?>) {
                Object msg = ((Map<?, ?>) item).get("msg");
                if (msg != null) {
                    parts.add(msg.toString());
                    continue;
                }
            }
            if (item != null) {
                parts.add(item.toString());
            }
        }
        return parts.isEmpty() ? "Validation error" : String.join("; ", parts);
    }

    private static String requireId(String value, String paramName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(paramName + " must not be blank");
        }
        return value.trim();
    }

    private static String encodePathSegment(String segment) {
        return URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String stripTrailingSlashes(String url) {
        int end = url.length();
        while (end > 0 && url.charAt(end - 1) == '/') {
            end--;
        }
        return url.substring(0, end);
    }

    /**
     * Builder for {@link AutotouchClient}.
     */
    public static final class Builder {
        private String apiKey;
        private String baseUrl = DEFAULT_BASE_URL;
        private HttpClient httpClient;
        private Duration timeout = DEFAULT_TIMEOUT;
        private String userAgent = DEFAULT_USER_AGENT;

        private Builder() {
        }

        /**
         * Sets the Autotouch Developer API key.
         *
         * @param apiKey Autotouch Developer API key
         * @return this builder
         */
        public Builder apiKey(String apiKey) {
            this.apiKey = apiKey;
            return this;
        }

        /**
         * Sets the API base URL. Defaults to {@link AutotouchClient#DEFAULT_BASE_URL}.
         *
         * @param baseUrl API base URL
         * @return this builder
         */
        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        /**
         * Supplies a custom {@link HttpClient} instance.
         *
         * @param httpClient custom {@link HttpClient}
         * @return this builder
         */
        public Builder httpClient(HttpClient httpClient) {
            this.httpClient = httpClient;
            return this;
        }

        /**
         * Sets the per-request timeout. Defaults to {@link AutotouchClient#DEFAULT_TIMEOUT}.
         *
         * @param timeout positive request timeout
         * @return this builder
         */
        public Builder timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        /**
         * Overrides the {@code User-Agent} request header.
         *
         * @param userAgent custom {@code User-Agent} value
         * @return this builder
         */
        public Builder userAgent(String userAgent) {
            this.userAgent = userAgent;
            return this;
        }

        /**
         * Builds an immutable {@link AutotouchClient} instance.
         *
         * @return configured {@link AutotouchClient}
         * @throws IllegalArgumentException if required parameters are invalid
         */
        public AutotouchClient build() {
            return new AutotouchClient(apiKey, baseUrl, httpClient, timeout, userAgent);
        }
    }
}

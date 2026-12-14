package ai.autotouch.sdk;

/**
 * Exception thrown when an Autotouch API request fails or returns a non-2xx HTTP status.
 */
public class AutotouchException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** @serial HTTP status code returned by the API, or {@code 0} for transport errors. */
    private final int statusCode;

    /** @serial Raw response body returned by the API, or {@code null} if unavailable. */
    private final String responseBody;

    /** @serial Request identifier from {@code X-Request-Id}, or {@code null} if absent. */
    private final String requestId;

    /**
     * Creates a new exception with an HTTP status code, raw response body, and error message.
     *
     * @param statusCode   HTTP status code returned by the API, or {@code 0} for transport errors
     * @param responseBody raw response body returned by the API, or {@code null} if unavailable
     * @param message      human-readable description of the error
     */
    public AutotouchException(int statusCode, String responseBody, String message) {
        this(statusCode, responseBody, message, null, null);
    }

    /**
     * Creates a new exception with an HTTP status code, raw response body, error message, and request ID.
     *
     * @param statusCode   HTTP status code returned by the API, or {@code 0} for transport errors
     * @param responseBody raw response body returned by the API, or {@code null} if unavailable
     * @param message      human-readable description of the error
     * @param requestId    request identifier returned in {@code X-Request-Id}, or {@code null}
     */
    public AutotouchException(int statusCode, String responseBody, String message, String requestId) {
        this(statusCode, responseBody, message, requestId, null);
    }

    /**
     * Creates a new exception wrapping an underlying cause.
     *
     * @param statusCode   HTTP status code returned by the API, or {@code 0} for transport errors
     * @param responseBody raw response body returned by the API, or {@code null} if unavailable
     * @param message      human-readable description of the error
     * @param cause        underlying cause of the failure
     */
    public AutotouchException(int statusCode, String responseBody, String message, Throwable cause) {
        this(statusCode, responseBody, message, null, cause);
    }

    /**
     * Creates a new exception with full diagnostic context.
     *
     * @param statusCode   HTTP status code returned by the API, or {@code 0} for transport errors
     * @param responseBody raw response body returned by the API, or {@code null} if unavailable
     * @param message      human-readable description of the error
     * @param requestId    request identifier returned in {@code X-Request-Id}, or {@code null}
     * @param cause        underlying cause of the failure, or {@code null}
     */
    public AutotouchException(int statusCode, String responseBody, String message, String requestId, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.responseBody = responseBody;
        this.requestId = requestId;
    }

    /**
     * Returns the HTTP status code from the API response, or {@code 0} for transport errors.
     *
     * @return HTTP status code
     */
    public int getStatusCode() {
        return statusCode;
    }

    /**
     * Returns the raw response body returned by the API, if available.
     *
     * @return raw response body, or {@code null}
     */
    public String getResponseBody() {
        return responseBody;
    }

    /**
     * Returns the {@code X-Request-Id} response header value, if present.
     *
     * @return request ID, or {@code null}
     */
    public String getRequestId() {
        return requestId;
    }

    /**
     * Reports whether this error represents an authentication or authorization failure (401 or 403).
     *
     * @return {@code true} if status code is 401 or 403
     */
    public boolean isAuthError() {
        return statusCode == 401 || statusCode == 403;
    }

    /**
     * Reports whether this error represents a not-found response (404).
     *
     * @return {@code true} if status code is 404
     */
    public boolean isNotFound() {
        return statusCode == 404;
    }

    /**
     * Reports whether this error represents a rate-limit response (429).
     *
     * @return {@code true} if status code is 429
     */
    public boolean isRateLimited() {
        return statusCode == 429;
    }
}

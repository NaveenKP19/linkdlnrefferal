package com.personalproject.linkdlnrefferal.exception;

/**
 * Raised when Gmail API email delivery fails (OAuth error, Gmail API 4xx/5xx, network, or MIME
 * problem). Callers in {@code com.personalproject.linkdlnrefferal.service.impl} deliberately
 * swallow this so email failure never rolls back business transactions.
 *
 * <p>Never include access tokens, refresh tokens, client secrets, passwords, or the OAuth
 * Authorization header in messages.
 */
public class GmailApiException extends RuntimeException {

    private final int statusCode;

    public GmailApiException(String message) {
        this(message, null, 0);
    }

    public GmailApiException(String message, Throwable cause) {
        this(message, cause, 0);
    }

    public GmailApiException(String message, Throwable cause, int statusCode) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    /** HTTP status from Gmail/OAuth, or 0 if not applicable. */
    public int getStatusCode() {
        return statusCode;
    }
}

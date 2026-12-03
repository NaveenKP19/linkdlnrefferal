package com.personalproject.linkdlnrefferal.service.impl;

import com.google.api.client.auth.oauth2.TokenResponseException;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpResponseException;
import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.model.Message;
import com.personalproject.linkdlnrefferal.exception.GmailApiException;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;
import java.util.Properties;

/**
 * Shared Gmail API sending service.
 *
 * <p>Both password-reset and notification emails go through this single implementation. It:
 * <ul>
 *   <li>uses OAuth 2.0 refresh-token authentication via the injected {@link Gmail} client
 *       (access-token refresh + caching is handled by the Google Auth library);</li>
 *   <li>sends <b>only over HTTPS</b> to {@link com.personalproject.linkdlnrefferal.config.GmailApiConfig#GMAIL_SEND_ENDPOINT}
 *       ({@code POST /gmail/v1/users/me/messages/send});</li>
 *   <li>builds a valid UTF-8 plain-text MIME message preserving From/To/Subject/body, Base64
 *       URL-safe encoded without padding, placed in {@link Message#setRaw(String)};</li>
 *   <li><b>never</b> logs access tokens, refresh tokens, client secrets, passwords, or the OAuth
 *       Authorization header;</li>
 *   <li>skips sending (safe warning) if Gmail is not configured, and throws
 *       {@link GmailApiException} on any OAuth/Gmail/network/MIME failure. Callers are responsible
 *       for swallowing it.</li>
 * </ul>
 */
@Service
public class GmailApiEmailService {

    private static final Logger log = LoggerFactory.getLogger(GmailApiEmailService.class);

    private final Gmail gmail;
    private final String senderEmail;
    private final boolean configured;

    public GmailApiEmailService(
            Gmail gmail,
            @Value("${app.gmail.client-id:}") String clientId,
            @Value("${app.gmail.client-secret:}") String clientSecret,
            @Value("${app.gmail.refresh-token:}") String refreshToken,
            @Value("${app.gmail.sender-email:}") String senderEmail
    ) {
        this.gmail = gmail;
        this.senderEmail = senderEmail == null ? "" : senderEmail.trim();
        this.configured = !isBlank(clientId) && !isBlank(clientSecret)
                && !isBlank(refreshToken) && !this.senderEmail.isEmpty();
    }

    /** True only when all Gmail OAuth + sender settings are present. */
    public boolean isConfigured() {
        return configured;
    }

    public String getSenderEmail() {
        return senderEmail;
    }

    /**
     * Send a UTF-8 plain-text email via the official Gmail API.
     *
     * @throws GmailApiException on OAuth authentication failure, Gmail API 400/401/403/429/5xx,
     *         network failure, or MIME construction failure. Never thrown for "not configured".
     */
    public void send(String to, String subject, String body) {
        if (!configured) {
            log.warn("Gmail API email skipped because Gmail is not configured");
            return;
        }
        if (isBlank(to)) {
            log.warn("Gmail API email skipped because recipient email is missing");
            return;
        }

        try {
            String raw = buildMimeRaw(senderEmail, to.trim(), nullToEmpty(subject), nullToEmpty(body));
            Message request = new Message().setRaw(raw);
            Message sent = gmail.users().messages().send("me", request).execute();
            // Success only if Gmail API confirmed (no exception); do not log sensitive data.
            log.debug("Gmail API accepted message{}", sent != null && sent.getId() != null ? " id=" + sent.getId() : "");
        } catch (GmailApiException e) {
            throw e;
        } catch (GoogleJsonResponseException e) {
            throw new GmailApiException("Gmail API error " + e.getStatusCode() + safeDetail(e), e, e.getStatusCode());
        } catch (TokenResponseException e) {
            // OAuth authentication failure: invalid client credentials, expired/revoked refresh token, etc.
            int status = parseStatus(e.getStatusCode(), e.getMessage());
            throw new GmailApiException("OAuth authentication failed for Gmail" + safeOAuth(e), e, status);
        } catch (HttpResponseException e) {
            throw new GmailApiException("Gmail API HTTP error " + e.getStatusCode() + safeDetailMessage(e.getMessage()), e, e.getStatusCode());
        } catch (MessagingException | IOException e) {
            // MIME construction or network failure (incl. OAuth token-refresh transport errors).
            throw new GmailApiException("Gmail API request could not be completed: " + e.getClass().getSimpleName(), e);
        } catch (RuntimeException e) {
            throw new GmailApiException("Gmail API request failed: " + e.getClass().getSimpleName(), e);
        }
    }

    /**
     * Build a UTF-8 plain-text MIME message and return its Base64 URL-safe, no-padding encoding,
     * ready for Gmail {@code Message.raw}.
     */
    public String buildMimeRaw(String from, String to, String subject, String body) throws MessagingException, IOException {
        Session session = Session.getInstance(new Properties());
        MimeMessage mime = new MimeMessage(session);
        mime.setFrom(new InternetAddress(from));
        mime.setRecipient(jakarta.mail.Message.RecipientType.TO, new InternetAddress(to));
        mime.setSubject(subject, StandardCharsets.UTF_8.name());
        mime.setText(body, StandardCharsets.UTF_8.name());
        mime.setHeader("Content-Type", "text/plain; charset=UTF-8");
        mime.setSentDate(new Date());
        mime.saveChanges();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        mime.writeTo(out);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    private static String safeDetail(GoogleJsonResponseException e) {
        // GoogleJsonResponseException#getMessage may echo request details; keep only a short, non-secret snippet.
        String detail = e.getDetails() != null ? e.getDetails().toString() : e.getStatusMessage();
        return detail == null ? "" : " : " + truncate(stripSecrets(detail));
    }

    private static String safeOAuth(TokenResponseException e) {
        String msg = e.getMessage();
        return msg == null ? "" : " : " + truncate(stripSecrets(msg));
    }

    private static String safeDetailMessage(String msg) {
        return msg == null ? "" : " : " + truncate(stripSecrets(msg));
    }

    private static String safeMessage(String msg) {
        return msg == null ? "" : " : " + truncate(stripSecrets(msg));
    }

    private static String stripSecrets(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replaceAll("(?i)(access_token|refresh_token|client_secret|id_token|authorization)\\s*[:=]\\s*\\S+", "$1=[REDACTED]")
                .replaceAll("(?i)Bearer\\s+\\S+", "Bearer [REDACTED]");
    }

    private static String truncate(String value) {
        return value.length() > 500 ? value.substring(0, 500) + "..." : value;
    }

    private static int parseStatus(int statusCode, String message) {
        if (statusCode > 0) {
            return statusCode;
        }
        // Fall back to classifying by message content.
        String msg = message == null ? "" : message.toLowerCase();
        if (msg.contains("invalid_grant")) return 400;
        if (msg.contains("invalid_client")) return 401;
        if (msg.contains("unauthorized_client")) return 401;
        if (msg.contains("403")) return 403;
        if (msg.contains("429")) return 429;
        return 0;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}

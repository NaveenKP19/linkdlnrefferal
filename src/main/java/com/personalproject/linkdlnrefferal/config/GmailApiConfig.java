package com.personalproject.linkdlnrefferal.config;

import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.http.HttpRequestInitializer;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.gmail.Gmail;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.UserCredentials;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.util.List;

/**
 * Builds the official Google Gmail API client using OAuth 2.0 refresh-token authentication.
 *
 * <p>Credentials are read from environment-backed configuration only; nothing sensitive is hardcoded
 * or logged. A missing/blank configuration does NOT fail application startup - email delivery is
 * treated as optional and skipped at send time.
 */
@Configuration
public class GmailApiConfig {

    /** Gmail send-only OAuth scope. */
    public static final String GMAIL_SEND_SCOPE = "https://www.googleapis.com/auth/gmail.send";

    /** Google OAuth 2.0 token endpoint used for refreshing access tokens. */
    public static final String TOKEN_SERVER_URI = "https://oauth2.googleapis.com/token";

    /** Official Gmail API send endpoint (informational; the library builds it). */
    public static final String GMAIL_SEND_ENDPOINT =
            "https://gmail.googleapis.com/gmail/v1/users/me/messages/send";

    private static final String APPLICATION_NAME = "ReferLink";

    private static final Logger log = LoggerFactory.getLogger(GmailApiConfig.class);

    @Bean
    public Gmail gmail(
            @Value("${app.gmail.client-id:}") String clientId,
            @Value("${app.gmail.client-secret:}") String clientSecret,
            @Value("${app.gmail.refresh-token:}") String refreshToken
    ) {
        HttpTransport transport = buildTransport();
        JsonFactory jsonFactory = GsonFactory.getDefaultInstance();
        GoogleCredentials credentials = createCredentials(clientId, clientSecret, refreshToken);
        HttpRequestInitializer initializer = new HttpCredentialsAdapter(credentials);

        return new Gmail.Builder(transport, jsonFactory, initializer)
                .setApplicationName(APPLICATION_NAME)
                .build();
    }

    /**
     * Creates OAuth 2.0 user credentials backed by a refresh token. The Google Auth library
     * automatically exchanges the refresh token for access tokens, caches them, and refreshes
     * them when expired. No network call is made here; token refresh happens lazily per request.
     */
    public static GoogleCredentials createCredentials(String clientId, String clientSecret, String refreshToken) {
        UserCredentials base = UserCredentials.newBuilder()
                .setClientId(clean(clientId))
                .setClientSecret(clean(clientSecret))
                .setRefreshToken(clean(refreshToken))
                .setTokenServerUri(URI.create(TOKEN_SERVER_URI))
                .build();
        return base.createScoped(List.of(GMAIL_SEND_SCOPE));
    }

    private static HttpTransport buildTransport() {
        try {
            return GoogleNetHttpTransport.newTrustedTransport();
        } catch (IOException | GeneralSecurityException e) {
            log.warn("Could not create a trusted HTTPS transport for Gmail API; falling back to JDK transport. Reason: {}",
                    e.getClass().getSimpleName());
            return new NetHttpTransport();
        }
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}

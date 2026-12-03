package com.personalproject.linkdlnrefferal.config;

import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.UserCredentials;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GmailApiConfigTest {

    @Test
    void createCredentialsUsesOAuthRefreshTokenAndGmailSendScope() {
        GoogleCredentials credentials = GmailApiConfig.createCredentials("client-id", "client-secret", "refresh-token");

        assertThat(credentials).isInstanceOf(UserCredentials.class);
        UserCredentials userCredentials = (UserCredentials) credentials;
        assertThat(userCredentials.getClientId()).isEqualTo("client-id");
        assertThat(userCredentials.getClientSecret()).isEqualTo("client-secret");
        assertThat(userCredentials.getRefreshToken()).isEqualTo("refresh-token");
        assertThat(GmailApiConfig.GMAIL_SEND_SCOPE).isEqualTo("https://www.googleapis.com/auth/gmail.send");
        assertThat(GmailApiConfig.TOKEN_SERVER_URI).isEqualTo("https://oauth2.googleapis.com/token");
        assertThat(GmailApiConfig.GMAIL_SEND_SCOPE).isEqualTo("https://www.googleapis.com/auth/gmail.send");
        assertThat(GmailApiConfig.TOKEN_SERVER_URI).isEqualTo("https://oauth2.googleapis.com/token");
        assertThat(GmailApiConfig.GMAIL_SEND_ENDPOINT)
                .isEqualTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/send");
    }

    @Test
    void createCredentialsToleratesBlankInputWithoutFailingStartup() {
        GoogleCredentials credentials = GmailApiConfig.createCredentials(null, null, null);
        assertThat(credentials).isInstanceOf(UserCredentials.class);
    }

    @Test
    void successfulAccessTokenRefresh() throws Exception {
        String json = "{\"access_token\":\"ya29.test-access\",\"expires_in\":3599,\"token_type\":\"Bearer\","
                + "\"scope\":\"https://www.googleapis.com/auth/gmail.send\"}";
        MockHttpTransport transport = new MockHttpTransport.Builder()
                .setLowLevelHttpResponse(new MockLowLevelHttpResponse().setStatusCode(200).setContent(json))
                .build();

        UserCredentials credentials = UserCredentials.newBuilder()
                .setClientId("client-id")
                .setClientSecret("client-secret")
                .setRefreshToken("refresh-token")
                .setTokenServerUri(URI.create(GmailApiConfig.TOKEN_SERVER_URI))
                .setHttpTransportFactory(() -> transport)
                .build();

        AccessToken token = credentials.refreshAccessToken();

        assertThat(token.getTokenValue()).isEqualTo("ya29.test-access");
        assertThat(token.getExpirationTime()).isNotNull();
    }

    @Test
    void invalidClientCredentialsFailTokenRefresh() {
        MockHttpTransport transport = tokenServerError(400, "{\"error\":\"invalid_client\"}");
        UserCredentials credentials = credentialsWith(transport, "wrong-secret", "refresh-token");

        assertThatThrownBy(credentials::refreshAccessToken).isInstanceOf(IOException.class);
    }

    @Test
    void expiredOrRevokedRefreshTokenFailsTokenRefresh() {
        MockHttpTransport transport = tokenServerError(400, "{\"error\":\"invalid_grant\"}");
        UserCredentials credentials = credentialsWith(transport, "client-secret", "revoked-refresh-token");

        assertThatThrownBy(credentials::refreshAccessToken).isInstanceOf(IOException.class);
    }

    private static MockHttpTransport tokenServerError(int status, String body) {
        return new MockHttpTransport.Builder()
                .setLowLevelHttpResponse(new MockLowLevelHttpResponse().setStatusCode(status).setContent(body))
                .build();
    }

    private static UserCredentials credentialsWith(MockHttpTransport transport, String secret, String refreshToken) {
        return UserCredentials.newBuilder()
                .setClientId("client-id")
                .setClientSecret(secret)
                .setRefreshToken(refreshToken)
                .setTokenServerUri(URI.create(GmailApiConfig.TOKEN_SERVER_URI))
                .setHttpTransportFactory(() -> transport)
                .build();
    }
}

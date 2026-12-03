package com.personalproject.linkdlnrefferal.service.impl;

import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException;
import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.model.Message;
import com.personalproject.linkdlnrefferal.exception.GmailApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GmailApiEmailServiceTest {

    @Mock Gmail gmail;
    @Mock Gmail.Users users;
    @Mock Gmail.Users.Messages messages;
    @Mock Gmail.Users.Messages.Send send;

    private GmailApiEmailService service;

    @BeforeEach
    void setUp() {
        service = new GmailApiEmailService(gmail, "client-id", "client-secret", "refresh-token", "sender@example.com");
    }

    private void stubSendChain() throws IOException {
        when(gmail.users()).thenReturn(users);
        when(users.messages()).thenReturn(messages);
        when(messages.send(anyString(), any(Message.class))).thenReturn(send);
    }

    @Test
    void sendsSuccessfullyThroughGmailApiAndBuildsBase64UrlMime() throws Exception {
        stubSendChain();
        when(send.execute()).thenReturn(new Message().setId("msg-1"));

        service.send("recipient@example.com", "Subject Line", "Plain UTF-8 body");

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(messages).send(eq("me"), captor.capture());
        verify(send).execute();

        String raw = captor.getValue().getRaw();
        assertThat(raw).isNotNull();
        assertThat(raw).doesNotContain("=");
        assertThat(raw).doesNotContain("+").doesNotContain("/");

        String mime = new String(Base64.getUrlDecoder().decode(raw), StandardCharsets.UTF_8);
        assertThat(mime).contains("From: sender@example.com");
        assertThat(mime).contains("To: recipient@example.com");
        assertThat(mime).containsIgnoringCase("subject");
        assertThat(mime).contains("text/plain").containsIgnoringCase("charset=UTF-8");
        assertThat(mime).contains("Plain UTF-8 body");
    }

    @Test
    void buildMimeRawPreservesFromToSubjectBodyAndBase64UrlSafeNoPadding() throws Exception {
        String raw = service.buildMimeRaw("sender@example.com", "recipient@example.com", "Hello", "Body");

        assertThat(raw).doesNotContain("=").doesNotContain("+").doesNotContain("/");
        String mime = new String(Base64.getUrlDecoder().decode(raw), StandardCharsets.UTF_8);
        assertThat(mime)
                .contains("From: sender@example.com")
                .contains("To: recipient@example.com")
                .contains("Subject: Hello");
    }

    @Test
    void successfulExecutionDoesNotThrow() throws Exception {
        stubSendChain();
        when(send.execute()).thenReturn(new Message().setId("ok"));
        assertThatCode(() -> service.send("r@example.com", "s", "b")).doesNotThrowAnyException();
    }

    @Test
    void throwsOnGmailApi400() throws Exception {
        stubSendChain();
        when(send.execute()).thenThrow(googleError(400, "Bad Request"));
        assertThatThrownBy(() -> service.send("r@example.com", "s", "b"))
                .isInstanceOf(GmailApiException.class)
                .satisfies(e -> assertThat(((GmailApiException) e).getStatusCode()).isEqualTo(400));
    }

    @Test
    void throwsOnGmailApi401() throws Exception {
        stubSendChain();
        when(send.execute()).thenThrow(googleError(401, "Unauthorized"));
        assertThatThrownBy(() -> service.send("r@example.com", "s", "b"))
                .isInstanceOf(GmailApiException.class)
                .satisfies(e -> assertThat(((GmailApiException) e).getStatusCode()).isEqualTo(401));
    }

    @Test
    void throwsOnGmailApi403() throws Exception {
        stubSendChain();
        when(send.execute()).thenThrow(googleError(403, "Forbidden"));
        assertThatThrownBy(() -> service.send("r@example.com", "s", "b"))
                .isInstanceOf(GmailApiException.class)
                .satisfies(e -> assertThat(((GmailApiException) e).getStatusCode()).isEqualTo(403));
    }

    @Test
    void throwsOnGmailApi429() throws Exception {
        stubSendChain();
        when(send.execute()).thenThrow(http(429, "Too Many Requests"));
        assertThatThrownBy(() -> service.send("r@example.com", "s", "b"))
                .isInstanceOf(GmailApiException.class)
                .satisfies(e -> assertThat(((GmailApiException) e).getStatusCode()).isEqualTo(429));
    }

    @Test
    void throwsOnGmailApi5xx() throws Exception {
        stubSendChain();
        when(send.execute()).thenThrow(googleError(503, "Service Unavailable"));
        assertThatThrownBy(() -> service.send("r@example.com", "s", "b"))
                .isInstanceOf(GmailApiException.class)
                .satisfies(e -> assertThat(((GmailApiException) e).getStatusCode()).isEqualTo(503));
    }

    @Test
    void throwsOnInvalidClientCredentials() throws Exception {
        stubSendChain();
        when(send.execute()).thenThrow(new IOException("invalid_client"));
        assertThatThrownBy(() -> service.send("r@example.com", "s", "b"))
                .isInstanceOf(GmailApiException.class);
    }

    @Test
    void throwsOnExpiredOrRevokedRefreshToken() throws Exception {
        stubSendChain();
        when(send.execute()).thenThrow(new IOException("invalid_grant: Token has been expired or revoked"));
        assertThatThrownBy(() -> service.send("r@example.com", "s", "b"))
                .isInstanceOf(GmailApiException.class);
    }

    @Test
    void throwsOnNetworkFailure() throws Exception {
        stubSendChain();
        when(send.execute()).thenThrow(new IOException("connection reset"));
        assertThatThrownBy(() -> service.send("r@example.com", "s", "b"))
                .isInstanceOf(GmailApiException.class);
    }

    @Test
    void sharedServiceRethrowsGmailApiExceptionForImplementationsToSwallow() throws Exception {
        stubSendChain();
        when(send.execute()).thenThrow(new IOException("boom"));
        assertThatThrownBy(() -> service.send("r@example.com", "s", "b")).isInstanceOf(GmailApiException.class);
    }

    @Test
    void skipsWhenNotConfigured() throws Exception {
        GmailApiEmailService unconfigured = new GmailApiEmailService(gmail, "", "", "", "");
        assertThat(unconfigured.isConfigured()).isFalse();
        assertThatCode(() -> unconfigured.send("r@example.com", "s", "b")).doesNotThrowAnyException();
        verify(gmail, never()).users();
    }

    @Test
    void skipsBlankRecipient() throws Exception {
        assertThatCode(() -> service.send("  ", "s", "b")).doesNotThrowAnyException();
        verify(gmail, never()).users();
    }

    private static HttpResponseException http(int status, String msg) {
        return new HttpResponseException.Builder(status, msg, new HttpHeaders()).build();
    }

    private static GoogleJsonResponseException googleError(int status, String msg) {
        return new GoogleJsonResponseException(new HttpResponseException.Builder(status, msg, new HttpHeaders()), null);
    }
}

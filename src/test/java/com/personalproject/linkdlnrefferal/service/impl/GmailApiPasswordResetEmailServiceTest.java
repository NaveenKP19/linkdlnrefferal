package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.exception.GmailApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class GmailApiPasswordResetEmailServiceTest {

    @Mock GmailApiEmailService gmailApiEmailService;
    @InjectMocks GmailApiPasswordResetEmailService service;

    @Test
    void sendsPasswordResetEmailWithUnchangedContent() {
        service.sendPasswordResetEmail("user@example.com", "Ada", "http://localhost:4200/reset-password?token=abc", 30);

        verify(gmailApiEmailService).send(
                eq("user@example.com"),
                eq("Reset your ReferLink password"),
                argThat(body ->
                        body.contains("Hello Ada,")
                                && body.contains("http://localhost:4200/reset-password?token=abc")
                                && body.contains("This link expires in 30 minutes.")
                                && body.contains("If you did not request this, you can ignore this email.")));
    }

    @Test
    void usesGreetingFallbackWhenNameBlank() {
        service.sendPasswordResetEmail("user@example.com", "  ", "url", 30);
        verify(gmailApiEmailService).send(anyString(), anyString(), argThat(body -> body.startsWith("Hello there,")));
    }

    @Test
    void expiryMinutesPassedThrough() {
        service.sendPasswordResetEmail("user@example.com", "Ada", "url", 45);
        verify(gmailApiEmailService).send(anyString(), anyString(), argThat(body -> body.contains("This link expires in 45 minutes.")));
    }

    @Test
    void emailFailureIsLoggedSwallowedAndDoesNotPropagate() {
        doThrow(new GmailApiException("Gmail API error 403", null, 403))
                .when(gmailApiEmailService).send(anyString(), anyString(), anyString());

        assertThatCode(() -> service.sendPasswordResetEmail("user@example.com", "Ada", "url", 30))
                .doesNotThrowAnyException();
    }

    @Test
    void preservesInterfaceContract() throws NoSuchMethodException {
        var m = GmailApiPasswordResetEmailService.class
                .getMethod("sendPasswordResetEmail", String.class, String.class, String.class, long.class);
        assertThat(m.getReturnType()).isEqualTo(void.class);
    }
}

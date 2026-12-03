package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.entity.UserAccount;
import com.personalproject.linkdlnrefferal.exception.GmailApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class GmailApiNotificationEmailServiceTest {

    @Mock GmailApiEmailService gmailApiEmailService;
    @InjectMocks GmailApiNotificationEmailService service;

    @Test
    void sendsNotificationEmailWithUnchangedRecipientSubjectBody() {
        UserAccount user = user("ada@example.com");

        service.sendNotificationEmail(user, "Follow-up due today: Acme", "Hello Ada,\n\nmessage\n\nlink\n");

        verify(gmailApiEmailService).send(
                eq("ada@example.com"),
                eq("Follow-up due today: Acme"),
                eq("Hello Ada,\n\nmessage\n\nlink\n"));
    }

    @Test
    void skipsBlankRecipient() {
        assertThatCode(() -> service.sendNotificationEmail(user("  "), "s", "b")).doesNotThrowAnyException();
        verify(gmailApiEmailService, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void skipsNullUser() {
        assertThatCode(() -> service.sendNotificationEmail(null, "s", "b")).doesNotThrowAnyException();
        verify(gmailApiEmailService, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void emailFailureIsLoggedSwallowedAndDoesNotPropagate() {
        UserAccount user = user("ada@example.com");
        doThrow(new GmailApiException("Gmail API error 429", null, 429))
                .when(gmailApiEmailService).send(anyString(), anyString(), anyString());

        assertThatCode(() -> service.sendNotificationEmail(user, "s", "b")).doesNotThrowAnyException();
    }

    @Test
    void preservesInterfaceContract() throws NoSuchMethodException {
        var m = GmailApiNotificationEmailService.class
                .getMethod("sendNotificationEmail", UserAccount.class, String.class, String.class);
        assertThat(m.getReturnType()).isEqualTo(void.class);
    }

    private static UserAccount user(String email) {
        UserAccount user = new UserAccount();
        user.setEmail(email);
        user.setFirstName("Ada");
        return user;
    }
}

package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.service.PasswordResetEmailService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Gmail API replacement for {@code SmtpPasswordResetEmailService}. Implements the unchanged
 * {@link PasswordResetEmailService} contract and preserves the original plain-text email content.
 *
 * <p>A Gmail API failure is <b>logged and swallowed</b> (matching the previous SMTP implementation)
 * so it cannot roll back {@code PasswordResetServiceImpl}'s transaction, cannot delete the
 * password-reset token, and cannot change the existing {@code 204} response.
 */
@Service
@RequiredArgsConstructor
public class GmailApiPasswordResetEmailService implements PasswordResetEmailService {

    private static final Logger log = LoggerFactory.getLogger(GmailApiPasswordResetEmailService.class);

    private static final String SUBJECT = "Reset your ReferLink password";

    private final GmailApiEmailService gmailApiEmailService;

    @Override
    public void sendPasswordResetEmail(String to, String firstName, String resetUrl, long expiresInMinutes) {
        try {
            gmailApiEmailService.send(to, SUBJECT, buildBody(firstName, resetUrl, expiresInMinutes));
        } catch (RuntimeException exception) {
            log.warn("Unable to send password reset email", exception);
        }
    }

    // Unchanged content from SmtpPasswordResetEmailService.
    private String buildBody(String firstName, String resetUrl, long expiresInMinutes) {
        String greetingName = firstName == null || firstName.isBlank() ? "there" : firstName.trim();
        return "Hello " + greetingName + ",\n\n"
                + "Use the link below to reset your ReferLink password:\n\n"
                + resetUrl + "\n\n"
                + "This link expires in " + expiresInMinutes + " minutes. "
                + "If you did not request this, you can ignore this email.\n";
    }
}

package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.service.PasswordResetEmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Legacy SMTP implementation, kept for reference/fallback but NOT registered as a Spring bean
 * ({@code @Service} removed). The active {@link PasswordResetEmailService} is
 * {@link GmailApiPasswordResetEmailService}. Uncommitted logging change preserved.
 */
public class SmtpPasswordResetEmailService implements PasswordResetEmailService {

    private static final Logger log = LoggerFactory.getLogger(SmtpPasswordResetEmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String mailFrom;

    public SmtpPasswordResetEmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${app.mail.from:no-reply@referlink.local}") String mailFrom
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = mailHost;
        this.mailFrom = mailFrom;
    }

    @Override
    public void sendPasswordResetEmail(String to, String firstName, String resetUrl, long expiresInMinutes) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || mailHost == null || mailHost.isBlank()) {
            log.warn("Password reset email skipped because SMTP is not configured");
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(to);
        message.setSubject("Reset your ReferLink password");
        message.setText(buildBody(firstName, resetUrl, expiresInMinutes));

        try {
            mailSender.send(message);
        } catch (RuntimeException exception) {
            log.warn("Unable to send password reset email", exception);
        }
    }

    private String buildBody(String firstName, String resetUrl, long expiresInMinutes) {
        String greetingName = firstName == null || firstName.isBlank() ? "there" : firstName.trim();
        return "Hello " + greetingName + ",\n\n"
                + "Use the link below to reset your ReferLink password:\n\n"
                + resetUrl + "\n\n"
                + "This link expires in " + expiresInMinutes + " minutes. "
                + "If you did not request this, you can ignore this email.\n";
    }
}

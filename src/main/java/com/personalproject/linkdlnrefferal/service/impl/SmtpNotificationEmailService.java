package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.entity.UserAccount;
import com.personalproject.linkdlnrefferal.service.NotificationEmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Legacy SMTP implementation, kept for reference/fallback but NOT registered as a Spring bean
 * ({@code @Service} removed). The active {@link NotificationEmailService} is
 * {@link GmailApiNotificationEmailService}. Uncommitted logging change preserved.
 */
public class SmtpNotificationEmailService implements NotificationEmailService {

    private static final Logger log = LoggerFactory.getLogger(SmtpNotificationEmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String mailFrom;

    public SmtpNotificationEmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${app.mail.from:no-reply@referlink.local}") String mailFrom
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = mailHost;
        this.mailFrom = mailFrom;
    }

    @Override
    public void sendNotificationEmail(UserAccount user, String subject, String body) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || mailHost == null || mailHost.isBlank()) {
            log.warn("Notification email skipped because SMTP is not configured");
            return;
        }
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            log.warn("Notification email skipped because recipient email is missing");
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(user.getEmail());
        message.setSubject(subject);
        message.setText(body);

        try {
            mailSender.send(message);
        } catch (RuntimeException exception) {
            log.warn("Unable to send notification email", exception);
        }
    }
}

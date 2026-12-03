package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.entity.UserAccount;
import com.personalproject.linkdlnrefferal.service.NotificationEmailService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Gmail API replacement for {@code SmtpNotificationEmailService}. Implements the unchanged
 * {@link NotificationEmailService} contract and preserves recipient, subject, body, sender, and
 * existing notification workflow.
 *
 * <p>A Gmail API failure is <b>logged and swallowed</b> (matching the previous SMTP implementation)
 * so it cannot roll back {@code NotificationServiceImpl}'s transaction or undo the already-saved
 * in-app notification.
 */
@Service
@RequiredArgsConstructor
public class GmailApiNotificationEmailService implements NotificationEmailService {

    private static final Logger log = LoggerFactory.getLogger(GmailApiNotificationEmailService.class);

    private final GmailApiEmailService gmailApiEmailService;

    @Override
    public void sendNotificationEmail(UserAccount user, String subject, String body) {
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            log.warn("Notification email skipped because recipient email is missing");
            return;
        }

        try {
            gmailApiEmailService.send(user.getEmail(), subject, body);
        } catch (RuntimeException exception) {
            log.warn("Unable to send notification email", exception);
        }
    }
}

package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.dto.response.NotificationResponse;
import com.personalproject.linkdlnrefferal.dto.response.NotificationUnreadCountResponse;
import com.personalproject.linkdlnrefferal.entity.FollowUp;
import com.personalproject.linkdlnrefferal.entity.JobApplication;
import com.personalproject.linkdlnrefferal.entity.Notification;
import com.personalproject.linkdlnrefferal.entity.ReferralRequest;
import com.personalproject.linkdlnrefferal.entity.UserAccount;
import com.personalproject.linkdlnrefferal.entity.UserPreference;
import com.personalproject.linkdlnrefferal.enums.NotificationType;
import com.personalproject.linkdlnrefferal.exception.ResourceNotFoundException;
import com.personalproject.linkdlnrefferal.mapper.NotificationMapper;
import com.personalproject.linkdlnrefferal.repository.NotificationRepository;
import com.personalproject.linkdlnrefferal.repository.UserAccountRepository;
import com.personalproject.linkdlnrefferal.repository.UserPreferenceRepository;
import com.personalproject.linkdlnrefferal.security.AuthenticatedUserService;
import com.personalproject.linkdlnrefferal.service.NotificationEmailService;
import com.personalproject.linkdlnrefferal.service.NotificationService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final UserAccountRepository userAccountRepository;
    private final NotificationMapper notificationMapper;
    private final NotificationEmailService notificationEmailService;
    private final AuthenticatedUserService authenticatedUserService;

    @Value("${app.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    @Override
    public List<NotificationResponse> getAll(boolean unreadOnly) {
        Long userId = currentUserId();
        List<Notification> notifications = unreadOnly
                ? notificationRepository.findAllByUserIdAndReadAtIsNullOrderByCreatedAtDesc(userId)
                : notificationRepository.findAllByUserIdOrderByCreatedAtDesc(userId);

        return notifications.stream()
                .map(notificationMapper::toResponse)
                .toList();
    }

    @Override
    public NotificationUnreadCountResponse getUnreadCount() {
        return new NotificationUnreadCountResponse(
                notificationRepository.countByUserIdAndReadAtIsNull(currentUserId())
        );
    }

    @Override
    public NotificationResponse markRead(Long id) {
        Notification notification = notificationRepository.findByIdAndUserId(id, currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with ID: " + id));

        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now());
            notification = notificationRepository.save(notification);
        }

        return notificationMapper.toResponse(notification);
    }

    @Override
    public void markAllRead() {
        notificationRepository.markAllRead(currentUserId(), LocalDateTime.now());
    }

    @Override
    public void notifyFollowUpReminder(FollowUp followUp) {
        if (followUp == null || isCompleted(followUp) || followUp.getDueDate() == null
                || !isDue(followUp.getStatus())) {
            return;
        }

        String contactName = cleanOrDefault(followUp.getContactName(), "your contact");
        String company = cleanOrDefault(followUp.getCompany(), "their company");
        String title = "Follow-up " + followUp.getStatus().toLowerCase() + ": " + company;
        String message = "Your follow-up with " + contactName + " at " + company
                + " is " + followUp.getStatus().toLowerCase() + ".";
        String dedupeKey = "follow-up-reminder:" + followUp.getId() + ":"
                + followUp.getDueDate() + ":" + followUp.getStatus();

        createNotification(
                followUp.getUserId(),
                NotificationType.FOLLOW_UP_REMINDER,
                title,
                message,
                "/follow-ups",
                dedupeKey,
                true
        );
    }

    @Override
    public void notifyReferralStatusChanged(ReferralRequest referralRequest, String previousStatus) {
        if (referralRequest == null || sameStatus(previousStatus, referralRequest.getStatus())) {
            return;
        }

        String contactName = cleanOrDefault(referralRequest.getContactName(), "your contact");
        String company = cleanOrDefault(referralRequest.getCompany(), "their company");
        String status = cleanOrDefault(referralRequest.getStatus(), "Updated");
        String title = "Referral request " + status;
        String message = "Your referral request with " + contactName + " at " + company
                + statusChangeMessage(previousStatus, status) + ".";
        createNotification(
                referralRequest.getUserId(),
                NotificationType.REFERRAL_STATUS,
                title,
                message,
                "/referrals",
                null,
                false
        );
    }

    @Override
    public void notifyApplicationStatusChanged(JobApplication application, String previousStatus) {
        if (application == null || sameStatus(previousStatus, application.getStatus())) {
            return;
        }

        String company = cleanOrDefault(application.getCompany(), "your company");
        String role = cleanOrDefault(application.getRole(), "your role");
        String status = cleanOrDefault(application.getStatus(), "Updated");
        String title = "Application " + status;
        String message = "Your application for " + role + " at " + company
                + statusChangeMessage(previousStatus, status) + ".";
        createNotification(
                application.getUserId(),
                NotificationType.APPLICATION_STATUS,
                title,
                message,
                "/applications",
                null,
                false
        );
    }

    private void createNotification(
            Long userId,
            NotificationType type,
            String title,
            String message,
            String actionUrl,
            String dedupeKey,
            boolean reminder
    ) {
        if (userId == null) {
            return;
        }

        UserPreference preference = userPreferenceRepository.findByUserId(userId).orElse(null);
        if (reminder && preference != null && !preference.isReminderNotifications()) {
            return;
        }
        if (dedupeKey != null && notificationRepository.existsByUserIdAndDedupeKey(userId, dedupeKey)) {
            return;
        }

        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setType(type);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setActionUrl(actionUrl);
        notification.setDedupeKey(dedupeKey);
        notificationRepository.save(notification);

        boolean emailEnabled = preference == null || preference.isEmailNotifications();
        if (!emailEnabled) {
            return;
        }

        userAccountRepository.findByIdAndActiveTrue(userId).ifPresent(user ->
                notificationEmailService.sendNotificationEmail(
                        user,
                        title,
                        buildEmailBody(user, message, actionUrl)
                )
        );
    }

    private String buildEmailBody(UserAccount user, String message, String actionUrl) {
        String greetingName = cleanOrDefault(user.getFirstName(), "there");
        StringBuilder body = new StringBuilder()
                .append("Hello ")
                .append(greetingName)
                .append(",\n\n")
                .append(message)
                .append("\n\n");

        if (actionUrl != null && !actionUrl.isBlank()) {
            body.append(normalizedFrontendUrl())
                    .append(actionUrl)
                    .append("\n\n");
        }

        body.append("Manage notification preferences in ReferLink settings.\n");
        return body.toString();
    }

    private String statusChangeMessage(String previousStatus, String status) {
        if (previousStatus == null || previousStatus.isBlank()) {
            return " is now " + status;
        }
        return " changed from " + previousStatus + " to " + status;
    }

    private boolean isCompleted(FollowUp followUp) {
        return followUp.getStatus() == null || "Completed".equalsIgnoreCase(followUp.getStatus());
    }

    private boolean isDue(String status) {
        return "Due Today".equalsIgnoreCase(status) || "Overdue".equalsIgnoreCase(status);
    }

    private boolean sameStatus(String first, String second) {
        return first == null ? second == null : first.equalsIgnoreCase(second);
    }

    private String normalizedFrontendUrl() {
        String baseUrl = frontendUrl == null ? "" : frontendUrl.trim();
        if (baseUrl.endsWith("/")) {
            return baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl;
    }

    private String cleanOrDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private Long currentUserId() {
        return authenticatedUserService.getCurrentUserAccount().getId();
    }
}

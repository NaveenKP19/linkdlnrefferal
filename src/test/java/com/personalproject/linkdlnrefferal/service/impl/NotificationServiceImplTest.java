package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.dto.response.NotificationResponse;
import com.personalproject.linkdlnrefferal.entity.FollowUp;
import com.personalproject.linkdlnrefferal.entity.JobApplication;
import com.personalproject.linkdlnrefferal.entity.Notification;
import com.personalproject.linkdlnrefferal.entity.UserAccount;
import com.personalproject.linkdlnrefferal.entity.UserPreference;
import com.personalproject.linkdlnrefferal.enums.NotificationType;
import com.personalproject.linkdlnrefferal.mapper.NotificationMapper;
import com.personalproject.linkdlnrefferal.repository.NotificationRepository;
import com.personalproject.linkdlnrefferal.repository.UserAccountRepository;
import com.personalproject.linkdlnrefferal.repository.UserPreferenceRepository;
import com.personalproject.linkdlnrefferal.security.AuthenticatedUserService;
import com.personalproject.linkdlnrefferal.service.NotificationEmailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private UserPreferenceRepository userPreferenceRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private NotificationMapper notificationMapper;

    @Mock
    private NotificationEmailService notificationEmailService;

    @Mock
    private AuthenticatedUserService authenticatedUserService;

    @InjectMocks
    private NotificationServiceImpl notificationService;

    @Test
    void notifyFollowUpReminderCreatesNotificationAndSendsEmail() {
        FollowUp followUp = followUp("Due Today");
        UserPreference preference = preference(true, true);
        UserAccount user = user();

        when(userPreferenceRepository.findByUserId(42L)).thenReturn(Optional.of(preference));
        when(notificationRepository.existsByUserIdAndDedupeKey(eq(42L), anyString())).thenReturn(false);
        when(notificationRepository.save(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(userAccountRepository.findByIdAndActiveTrue(42L)).thenReturn(Optional.of(user));

        notificationService.notifyFollowUpReminder(followUp);

        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notificationCaptor.capture());
        Notification saved = notificationCaptor.getValue();
        assertThat(saved.getType()).isEqualTo(NotificationType.FOLLOW_UP_REMINDER);
        assertThat(saved.getDedupeKey()).contains("follow-up-reminder:9");
        assertThat(saved.getActionUrl()).isEqualTo("/follow-ups");

        verify(notificationEmailService).sendNotificationEmail(
                eq(user),
                eq("Follow-up due today: Acme"),
                anyString()
        );
    }

    @Test
    void notifyFollowUpReminderSkipsWhenReminderNotificationsAreDisabled() {
        when(userPreferenceRepository.findByUserId(42L))
                .thenReturn(Optional.of(preference(false, true)));

        notificationService.notifyFollowUpReminder(followUp("Overdue"));

        verifyNoInteractions(notificationRepository, userAccountRepository, notificationEmailService);
    }

    @Test
    void notifyFollowUpReminderSkipsDuplicateDedupeKey() {
        when(userPreferenceRepository.findByUserId(42L))
                .thenReturn(Optional.of(preference(true, true)));
        when(notificationRepository.existsByUserIdAndDedupeKey(eq(42L), anyString())).thenReturn(true);

        notificationService.notifyFollowUpReminder(followUp("Overdue"));

        verify(notificationRepository, never()).save(any(Notification.class));
        verifyNoInteractions(userAccountRepository, notificationEmailService);
    }

    @Test
    void statusNotificationStaysInAppWhenEmailNotificationsAreDisabled() {
        UserPreference preference = preference(true, false);
        when(userPreferenceRepository.findByUserId(42L)).thenReturn(Optional.of(preference));
        when(notificationRepository.save(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        JobApplication application = new JobApplication();
        application.setId(5L);
        application.setUserId(42L);
        application.setCompany("Acme");
        application.setRole("Engineer");
        application.setStatus("Interviewing");

        notificationService.notifyApplicationStatusChanged(application, "Applied");

        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notificationCaptor.capture());
        assertThat(notificationCaptor.getValue().getType()).isEqualTo(NotificationType.APPLICATION_STATUS);
        assertThat(notificationCaptor.getValue().getMessage())
                .contains("changed from Applied to Interviewing");
        verifyNoInteractions(userAccountRepository, notificationEmailService);
    }

    @Test
    void markReadSetsReadTimestamp() {
        UserAccount user = user();
        Notification notification = new Notification();
        notification.setId(3L);
        notification.setUserId(42L);
        NotificationResponse response = new NotificationResponse();
        response.setId(3L);
        response.setRead(true);

        when(authenticatedUserService.getCurrentUserAccount()).thenReturn(user);
        when(notificationRepository.findByIdAndUserId(3L, 42L)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(notification)).thenReturn(notification);
        when(notificationMapper.toResponse(notification)).thenReturn(response);

        NotificationResponse result = notificationService.markRead(3L);

        assertThat(notification.getReadAt()).isNotNull();
        assertThat(result.isRead()).isTrue();
    }

    private FollowUp followUp(String status) {
        FollowUp followUp = new FollowUp();
        followUp.setId(9L);
        followUp.setUserId(42L);
        followUp.setContactName("Taylor");
        followUp.setCompany("Acme");
        followUp.setDueDate(LocalDate.now());
        followUp.setStatus(status);
        return followUp;
    }

    private UserPreference preference(boolean remindersEnabled, boolean emailEnabled) {
        UserPreference preference = new UserPreference();
        preference.setUserId(42L);
        preference.setReminderNotifications(remindersEnabled);
        preference.setEmailNotifications(emailEnabled);
        return preference;
    }

    private UserAccount user() {
        UserAccount user = new UserAccount();
        user.setId(42L);
        user.setFirstName("Ada");
        user.setEmail("ada@example.com");
        return user;
    }
}

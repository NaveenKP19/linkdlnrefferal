package com.personalproject.linkdlnrefferal.scheduler;

import com.personalproject.linkdlnrefferal.entity.FollowUp;
import com.personalproject.linkdlnrefferal.repository.FollowUpRepository;
import com.personalproject.linkdlnrefferal.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FollowUpReminderSchedulerTest {

    @Mock
    private FollowUpRepository followUpRepository;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private FollowUpReminderScheduler scheduler;

    @Test
    void refreshesDueStatusAndCreatesReminder() {
        FollowUp followUp = new FollowUp();
        followUp.setId(4L);
        followUp.setUserId(42L);
        followUp.setDueDate(LocalDate.now().minusDays(1));
        followUp.setStatus("Upcoming");

        when(followUpRepository.findAllByStatusNotAndDueDateLessThanEqual("Completed", LocalDate.now()))
                .thenReturn(List.of(followUp));
        when(followUpRepository.save(any(FollowUp.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        scheduler.sendFollowUpReminders();

        assertThat(followUp.getStatus()).isEqualTo("Overdue");
        verify(followUpRepository).save(followUp);
        verify(notificationService).notifyFollowUpReminder(followUp);
    }
}

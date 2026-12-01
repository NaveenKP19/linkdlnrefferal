package com.personalproject.linkdlnrefferal.scheduler;

import com.personalproject.linkdlnrefferal.entity.FollowUp;
import com.personalproject.linkdlnrefferal.repository.FollowUpRepository;
import com.personalproject.linkdlnrefferal.service.NotificationService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
@RequiredArgsConstructor
public class FollowUpReminderScheduler {

    private final FollowUpRepository followUpRepository;
    private final NotificationService notificationService;

    @Scheduled(cron = "${app.notifications.follow-up-reminder-cron:0 0 8 * * *}")
    @Transactional
    public void sendFollowUpReminders() {
        LocalDate today = LocalDate.now();

        for (FollowUp followUp : followUpRepository.findAllByStatusNotAndDueDateLessThanEqual("Completed", today)) {
            String resolvedStatus = resolveStatus(followUp.getDueDate(), today);
            if (!resolvedStatus.equals(followUp.getStatus())) {
                followUp.setStatus(resolvedStatus);
                followUpRepository.save(followUp);
            }
            notificationService.notifyFollowUpReminder(followUp);
        }
    }

    private String resolveStatus(LocalDate dueDate, LocalDate today) {
        if (dueDate == null || dueDate.isAfter(today)) {
            return "Upcoming";
        }
        if (dueDate.isEqual(today)) {
            return "Due Today";
        }
        return "Overdue";
    }
}

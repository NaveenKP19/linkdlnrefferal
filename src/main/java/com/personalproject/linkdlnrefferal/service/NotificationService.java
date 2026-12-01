package com.personalproject.linkdlnrefferal.service;

import com.personalproject.linkdlnrefferal.dto.response.NotificationResponse;
import com.personalproject.linkdlnrefferal.dto.response.NotificationUnreadCountResponse;
import com.personalproject.linkdlnrefferal.entity.FollowUp;
import com.personalproject.linkdlnrefferal.entity.JobApplication;
import com.personalproject.linkdlnrefferal.entity.ReferralRequest;

import java.util.List;

public interface NotificationService {

    List<NotificationResponse> getAll(boolean unreadOnly);

    NotificationUnreadCountResponse getUnreadCount();

    NotificationResponse markRead(Long id);

    void markAllRead();

    void notifyFollowUpReminder(FollowUp followUp);

    void notifyReferralStatusChanged(ReferralRequest referralRequest, String previousStatus);

    void notifyApplicationStatusChanged(JobApplication application, String previousStatus);
}

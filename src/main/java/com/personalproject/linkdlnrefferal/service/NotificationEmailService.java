package com.personalproject.linkdlnrefferal.service;

import com.personalproject.linkdlnrefferal.entity.UserAccount;

public interface NotificationEmailService {

    void sendNotificationEmail(UserAccount user, String subject, String body);
}

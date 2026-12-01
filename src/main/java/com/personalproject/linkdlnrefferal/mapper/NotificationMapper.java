package com.personalproject.linkdlnrefferal.mapper;

import com.personalproject.linkdlnrefferal.dto.response.NotificationResponse;
import com.personalproject.linkdlnrefferal.entity.Notification;
import org.springframework.stereotype.Component;

@Component
public class NotificationMapper {

    public NotificationResponse toResponse(Notification entity) {
        NotificationResponse response = new NotificationResponse();
        response.setId(entity.getId());
        response.setType(entity.getType());
        response.setTitle(entity.getTitle());
        response.setMessage(entity.getMessage());
        response.setActionUrl(entity.getActionUrl());
        response.setRead(entity.getReadAt() != null);
        response.setReadAt(entity.getReadAt());
        response.setCreatedAt(entity.getCreatedAt());
        return response;
    }
}

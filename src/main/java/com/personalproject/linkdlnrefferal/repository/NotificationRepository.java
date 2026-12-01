package com.personalproject.linkdlnrefferal.repository;

import com.personalproject.linkdlnrefferal.entity.Notification;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface NotificationRepository extends OwnedEntityRepository<Notification> {

    List<Notification> findAllByUserIdAndReadAtIsNullOrderByCreatedAtDesc(Long userId);

    Optional<Notification> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndDedupeKey(Long userId, String dedupeKey);

    long countByUserIdAndReadAtIsNull(Long userId);

    @Modifying
    @Query("""
            update Notification notification
            set notification.readAt = :readAt, notification.updatedAt = :readAt
            where notification.userId = :userId and notification.readAt is null
            """)
    int markAllRead(@Param("userId") Long userId, @Param("readAt") LocalDateTime readAt);
}

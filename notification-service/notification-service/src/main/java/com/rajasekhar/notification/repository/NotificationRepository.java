package com.rajasekhar.notification.repository;

import com.rajasekhar.notification.model.Notification;
import com.rajasekhar.notification.model.NotificationChannel;
import com.rajasekhar.notification.model.NotificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for Notification entity operations.
 * 
 * @author Rajasekhar Reddy Vaka
 */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /**
     * Find notification by idempotency key.
     */
    Optional<Notification> findByIdempotencyKey(String idempotencyKey);

    /**
     * Find all notifications for a user.
     */
    List<Notification> findByUserId(String userId);

    /**
     * Find notifications by user and channel.
     */
    List<Notification> findByUserIdAndChannel(String userId, NotificationChannel channel);

    /**
     * Find notifications by user and status.
     */
    List<Notification> findByUserIdAndStatus(String userId, NotificationStatus status);

    /**
     * Find notifications by user, channel, and status.
     */
    List<Notification> findByUserIdAndChannelAndStatus(
            String userId, 
            NotificationChannel channel, 
            NotificationStatus status);

    /**
     * Find scheduled notifications ready to be sent.
     */
    @Query("SELECT n FROM Notification n WHERE n.status = 'SCHEDULED' AND n.scheduledAt <= :now")
    List<Notification> findScheduledNotificationsReadyToSend(@Param("now") Instant now);

    /**
     * Find notifications stuck in processing (for cleanup).
     */
    @Query("SELECT n FROM Notification n WHERE n.status = 'PROCESSING' AND n.updatedAt < :threshold")
    List<Notification> findStuckNotifications(@Param("threshold") Instant threshold);

    /**
     * Count notifications by status for a user.
     */
    long countByUserIdAndStatus(String userId, NotificationStatus status);

    /**
     * Count notifications by channel and status within time range.
     */
    @Query("SELECT COUNT(n) FROM Notification n WHERE n.channel = :channel " +
           "AND n.status = :status AND n.createdAt BETWEEN :start AND :end")
    long countByChannelAndStatusInTimeRange(
            @Param("channel") NotificationChannel channel,
            @Param("status") NotificationStatus status,
            @Param("start") Instant start,
            @Param("end") Instant end);
}

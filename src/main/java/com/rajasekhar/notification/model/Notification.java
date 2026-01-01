package com.rajasekhar.notification.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Notification entity representing a single notification request.
 * 
 * Tracks the complete lifecycle of a notification from creation to delivery.
 */
@Entity
@Table(name = "notifications", indexes = {
    @Index(name = "idx_notifications_user_id", columnList = "userId"),
    @Index(name = "idx_notifications_status", columnList = "status"),
    @Index(name = "idx_notifications_channel", columnList = "channel"),
    @Index(name = "idx_notifications_created_at", columnList = "createdAt")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String userId;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private NotificationChannel channel;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private NotificationStatus status;

    @Enumerated(EnumType.STRING)
    private NotificationPriority priority;

    @Column(nullable = false)
    private String templateId;

    @Column(columnDefinition = "jsonb")
    @Convert(converter = JsonMapConverter.class)
    private Map<String, Object> data;

    @Column(columnDefinition = "jsonb")
    @Convert(converter = JsonMapConverter.class)
    private Map<String, String> metadata;

    // Recipient information
    private String recipientEmail;
    private String recipientPhone;
    private String recipientDeviceToken;

    // Delivery tracking
    private String externalMessageId;
    private Integer retryCount;
    private String failureReason;

    // Scheduling
    private Instant scheduledAt;
    private Instant sentAt;
    private Instant deliveredAt;
    private Instant readAt;

    // Idempotency
    @Column(unique = true)
    private String idempotencyKey;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    @Version
    private Long version;

    /**
     * Check if notification can be retried.
     */
    public boolean canRetry(int maxRetries) {
        return retryCount == null || retryCount < maxRetries;
    }

    /**
     * Increment retry count and update status.
     */
    public void incrementRetry() {
        this.retryCount = (this.retryCount == null) ? 1 : this.retryCount + 1;
        this.status = NotificationStatus.RETRYING;
    }

    /**
     * Mark notification as sent.
     */
    public void markSent(String externalId) {
        this.status = NotificationStatus.SENT;
        this.sentAt = Instant.now();
        this.externalMessageId = externalId;
    }

    /**
     * Mark notification as delivered.
     */
    public void markDelivered() {
        this.status = NotificationStatus.DELIVERED;
        this.deliveredAt = Instant.now();
    }

    /**
     * Mark notification as failed.
     */
    public void markFailed(String reason) {
        this.status = NotificationStatus.FAILED;
        this.failureReason = reason;
    }
}

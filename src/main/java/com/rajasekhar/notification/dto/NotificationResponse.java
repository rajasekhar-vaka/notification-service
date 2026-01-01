package com.rajasekhar.notification.dto;

import com.rajasekhar.notification.model.NotificationChannel;
import com.rajasekhar.notification.model.NotificationPriority;
import com.rajasekhar.notification.model.NotificationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Response DTO for notification details.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResponse {

    private UUID notificationId;
    private String userId;
    private NotificationChannel channel;
    private NotificationStatus status;
    private NotificationPriority priority;
    private String templateId;
    private Map<String, String> metadata;
    private String externalMessageId;
    private Integer retryCount;
    private String failureReason;
    private Instant scheduledAt;
    private Instant sentAt;
    private Instant deliveredAt;
    private Instant readAt;
    private Instant createdAt;
    private Instant estimatedDelivery;
}

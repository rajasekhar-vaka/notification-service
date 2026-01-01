package com.rajasekhar.notification.dto;

import com.rajasekhar.notification.model.NotificationChannel;
import com.rajasekhar.notification.model.NotificationPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * Request DTO for creating a notification.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationRequest {

    @NotBlank(message = "User ID is required")
    private String userId;

    @NotNull(message = "Channel is required")
    private NotificationChannel channel;

    @NotBlank(message = "Template ID is required")
    private String templateId;

    @Builder.Default
    private NotificationPriority priority = NotificationPriority.NORMAL;

    private Map<String, Object> data;

    private Map<String, String> metadata;

    // Optional recipient overrides
    private String recipientEmail;
    private String recipientPhone;
    private String recipientDeviceToken;

    // Scheduling
    private Instant scheduledAt;

    // Idempotency
    private String idempotencyKey;
}

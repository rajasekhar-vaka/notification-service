package com.rajasekhar.notification.dto;

import com.rajasekhar.notification.model.NotificationChannel;
import com.rajasekhar.notification.model.NotificationPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Request DTO for sending bulk notifications.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BulkNotificationRequest {

    @NotBlank(message = "Template ID is required")
    private String templateId;

    @NotNull(message = "Channel is required")
    private NotificationChannel channel;

    @NotEmpty(message = "At least one user ID is required")
    @Size(max = 10000, message = "Maximum 10000 users per batch")
    private List<String> userIds;

    @Builder.Default
    private NotificationPriority priority = NotificationPriority.NORMAL;

    private Map<String, Object> data;

    private Map<String, String> metadata;

    private Instant scheduledAt;
}

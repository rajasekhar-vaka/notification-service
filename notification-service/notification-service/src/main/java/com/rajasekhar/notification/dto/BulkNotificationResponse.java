package com.rajasekhar.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/**
 * Response DTO for bulk notification requests.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BulkNotificationResponse {

    private UUID batchId;
    private int totalRequested;
    private int accepted;
    private int rejected;
    private List<UUID> notificationIds;
    private List<RejectedNotification> rejections;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RejectedNotification {
        private String userId;
        private String reason;
    }
}

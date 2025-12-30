package com.rajasekhar.notification.controller;

import com.rajasekhar.notification.dto.*;
import com.rajasekhar.notification.model.NotificationChannel;
import com.rajasekhar.notification.model.NotificationStatus;
import com.rajasekhar.notification.service.NotificationService;
import com.rajasekhar.notification.service.RateLimitService;
import io.micrometer.core.annotation.Timed;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST API controller for notification operations.
 * 
 * Provides endpoints for:
 * - Creating single and bulk notifications
 * - Querying notification status
 * - Managing user notifications
 * - Rate limit information
 * 
 * @author Rajasekhar Reddy Vaka
 */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Slf4j
public class NotificationController {

    private final NotificationService notificationService;
    private final RateLimitService rateLimitService;

    /**
     * Create and send a single notification.
     * 
     * @param request Notification request
     * @return Created notification response
     */
    @PostMapping
    @Timed(value = "api.notification.create", description = "Time to create notification")
    public ResponseEntity<NotificationResponse> createNotification(
            @Valid @RequestBody NotificationRequest request) {
        
        log.info("Creating notification for user: {}, channel: {}", 
                request.getUserId(), request.getChannel());
        
        NotificationResponse response = notificationService.createNotification(request);
        
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Create and send bulk notifications.
     * 
     * @param request Bulk notification request
     * @return Bulk notification response with success/failure counts
     */
    @PostMapping("/bulk")
    @Timed(value = "api.notification.bulk", description = "Time to create bulk notifications")
    public ResponseEntity<BulkNotificationResponse> createBulkNotifications(
            @Valid @RequestBody BulkNotificationRequest request) {
        
        log.info("Creating bulk notifications for {} users", request.getUserIds().size());
        
        BulkNotificationResponse response = notificationService.createBulkNotifications(request);
        
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Get notification by ID.
     * 
     * @param notificationId Notification ID
     * @return Notification details
     */
    @GetMapping("/{notificationId}")
    @Timed(value = "api.notification.get", description = "Time to get notification")
    public ResponseEntity<NotificationResponse> getNotification(
            @PathVariable UUID notificationId) {
        
        NotificationResponse response = notificationService.getNotification(notificationId);
        
        return ResponseEntity.ok(response);
    }

    /**
     * Get notifications for a user.
     * 
     * @param userId User ID
     * @param channel Optional channel filter
     * @param status Optional status filter
     * @return List of user's notifications
     */
    @GetMapping("/user/{userId}")
    @Timed(value = "api.notification.user", description = "Time to get user notifications")
    public ResponseEntity<List<NotificationResponse>> getUserNotifications(
            @PathVariable String userId,
            @RequestParam(required = false) NotificationChannel channel,
            @RequestParam(required = false) NotificationStatus status) {
        
        List<NotificationResponse> notifications = notificationService
                .getUserNotifications(userId, channel, status);
        
        return ResponseEntity.ok(notifications);
    }

    /**
     * Cancel a scheduled notification.
     * 
     * @param notificationId Notification ID
     * @return Updated notification response
     */
    @PostMapping("/{notificationId}/cancel")
    @Timed(value = "api.notification.cancel", description = "Time to cancel notification")
    public ResponseEntity<NotificationResponse> cancelNotification(
            @PathVariable UUID notificationId) {
        
        log.info("Cancelling notification: {}", notificationId);
        
        NotificationResponse response = notificationService.cancelNotification(notificationId);
        
        return ResponseEntity.ok(response);
    }

    /**
     * Get rate limit status for a user.
     * 
     * @param userId User ID
     * @return Rate limit information
     */
    @GetMapping("/rate-limit/{userId}")
    public ResponseEntity<Map<String, Object>> getRateLimitStatus(
            @PathVariable String userId) {
        
        int userRemaining = rateLimitService.getUserRemainingQuota(userId);
        int emailRemaining = rateLimitService.getChannelRemainingQuota(NotificationChannel.EMAIL);
        int smsRemaining = rateLimitService.getChannelRemainingQuota(NotificationChannel.SMS);
        int pushRemaining = rateLimitService.getChannelRemainingQuota(NotificationChannel.PUSH);

        Map<String, Object> rateLimits = Map.of(
                "userId", userId,
                "userRemainingPerHour", userRemaining,
                "channelLimits", Map.of(
                        "EMAIL", emailRemaining,
                        "SMS", smsRemaining,
                        "PUSH", pushRemaining
                )
        );

        return ResponseEntity.ok(rateLimits);
    }

    /**
     * Health check endpoint.
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "notification-service"
        ));
    }
}

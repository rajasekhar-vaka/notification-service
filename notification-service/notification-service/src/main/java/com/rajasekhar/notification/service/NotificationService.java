package com.rajasekhar.notification.service;

import com.rajasekhar.notification.dto.*;
import com.rajasekhar.notification.exception.NotificationException;
import com.rajasekhar.notification.exception.RateLimitExceededException;
import com.rajasekhar.notification.model.*;
import com.rajasekhar.notification.producer.NotificationProducer;
import com.rajasekhar.notification.repository.NotificationRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Core notification service handling the complete notification lifecycle.
 * 
 * Responsibilities:
 * - Validate and create notifications
 * - Apply rate limiting
 * - Queue notifications for delivery
 * - Track delivery status
 * 
 * @author Rajasekhar Reddy Vaka
 */
@Service
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationProducer notificationProducer;
    private final TemplateService templateService;
    private final RateLimitService rateLimitService;
    private final UserPreferenceService userPreferenceService;
    
    // Metrics
    private final Counter notificationCreatedCounter;
    private final Counter notificationFailedCounter;
    private final Timer notificationProcessingTimer;

    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationProducer notificationProducer,
            TemplateService templateService,
            RateLimitService rateLimitService,
            UserPreferenceService userPreferenceService,
            MeterRegistry meterRegistry) {
        this.notificationRepository = notificationRepository;
        this.notificationProducer = notificationProducer;
        this.templateService = templateService;
        this.rateLimitService = rateLimitService;
        this.userPreferenceService = userPreferenceService;
        
        // Initialize metrics
        this.notificationCreatedCounter = Counter.builder("notification.created")
                .description("Total notifications created")
                .register(meterRegistry);
        this.notificationFailedCounter = Counter.builder("notification.failed")
                .description("Total notifications failed")
                .register(meterRegistry);
        this.notificationProcessingTimer = Timer.builder("notification.processing.time")
                .description("Notification processing time")
                .register(meterRegistry);
    }

    /**
     * Create and queue a single notification.
     * 
     * @param request Notification request
     * @return Notification response with ID and status
     * @throws RateLimitExceededException if user rate limit exceeded
     * @throws NotificationException if validation fails
     */
    @Transactional
    public NotificationResponse createNotification(NotificationRequest request) {
        return notificationProcessingTimer.record(() -> {
            log.info("Creating notification for user: {}, channel: {}", 
                    request.getUserId(), request.getChannel());

            // Check idempotency
            if (request.getIdempotencyKey() != null) {
                Optional<Notification> existing = notificationRepository
                        .findByIdempotencyKey(request.getIdempotencyKey());
                if (existing.isPresent()) {
                    log.info("Duplicate request detected, returning existing notification");
                    return mapToResponse(existing.get());
                }
            }

            // Validate template exists
            templateService.getTemplate(request.getTemplateId())
                    .orElseThrow(() -> new NotificationException(
                            "Template not found: " + request.getTemplateId()));

            // Check rate limits (skip for CRITICAL priority)
            if (request.getPriority() != NotificationPriority.CRITICAL) {
                checkRateLimits(request.getUserId(), request.getChannel());
            }

            // Check user preferences
            if (!userPreferenceService.canSendNotification(
                    request.getUserId(), request.getChannel())) {
                throw new NotificationException(
                        "User has opted out of " + request.getChannel() + " notifications");
            }

            // Create notification entity
            Notification notification = buildNotification(request);
            
            // Determine if scheduled or immediate
            if (request.getScheduledAt() != null && 
                    request.getScheduledAt().isAfter(Instant.now())) {
                notification.setStatus(NotificationStatus.SCHEDULED);
            } else {
                notification.setStatus(NotificationStatus.QUEUED);
            }

            // Save to database
            notification = notificationRepository.save(notification);
            
            // Queue for delivery (if not scheduled)
            if (notification.getStatus() == NotificationStatus.QUEUED) {
                notificationProducer.sendNotification(notification);
            }

            notificationCreatedCounter.increment();
            
            log.info("Notification created successfully: {}", notification.getId());
            return mapToResponse(notification);
        });
    }

    /**
     * Create bulk notifications for multiple users.
     * 
     * @param request Bulk notification request
     * @return Bulk response with success/failure counts
     */
    @Transactional
    public BulkNotificationResponse createBulkNotifications(BulkNotificationRequest request) {
        log.info("Creating bulk notifications for {} users", request.getUserIds().size());

        UUID batchId = UUID.randomUUID();
        List<UUID> successIds = new ArrayList<>();
        List<BulkNotificationResponse.RejectedNotification> rejections = new ArrayList<>();

        // Process in parallel for better performance
        List<CompletableFuture<Void>> futures = request.getUserIds().stream()
                .map(userId -> CompletableFuture.runAsync(() -> {
                    try {
                        NotificationRequest singleRequest = NotificationRequest.builder()
                                .userId(userId)
                                .channel(request.getChannel())
                                .templateId(request.getTemplateId())
                                .priority(request.getPriority())
                                .data(request.getData())
                                .metadata(request.getMetadata())
                                .scheduledAt(request.getScheduledAt())
                                .build();

                        NotificationResponse response = createNotification(singleRequest);
                        synchronized (successIds) {
                            successIds.add(response.getNotificationId());
                        }
                    } catch (Exception e) {
                        synchronized (rejections) {
                            rejections.add(BulkNotificationResponse.RejectedNotification.builder()
                                    .userId(userId)
                                    .reason(e.getMessage())
                                    .build());
                        }
                    }
                }))
                .collect(Collectors.toList());

        // Wait for all to complete
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

        return BulkNotificationResponse.builder()
                .batchId(batchId)
                .totalRequested(request.getUserIds().size())
                .accepted(successIds.size())
                .rejected(rejections.size())
                .notificationIds(successIds)
                .rejections(rejections)
                .build();
    }

    /**
     * Get notification by ID.
     * 
     * @param notificationId Notification ID
     * @return Notification response
     */
    @Transactional(readOnly = true)
    public NotificationResponse getNotification(UUID notificationId) {
        return notificationRepository.findById(notificationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new NotificationException(
                        "Notification not found: " + notificationId));
    }

    /**
     * Get notifications for a user.
     * 
     * @param userId User ID
     * @param channel Optional channel filter
     * @param status Optional status filter
     * @return List of notifications
     */
    @Transactional(readOnly = true)
    public List<NotificationResponse> getUserNotifications(
            String userId, 
            NotificationChannel channel, 
            NotificationStatus status) {
        List<Notification> notifications;
        
        if (channel != null && status != null) {
            notifications = notificationRepository
                    .findByUserIdAndChannelAndStatus(userId, channel, status);
        } else if (channel != null) {
            notifications = notificationRepository.findByUserIdAndChannel(userId, channel);
        } else if (status != null) {
            notifications = notificationRepository.findByUserIdAndStatus(userId, status);
        } else {
            notifications = notificationRepository.findByUserId(userId);
        }

        return notifications.stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    /**
     * Cancel a scheduled notification.
     * 
     * @param notificationId Notification ID
     * @return Updated notification response
     */
    @Transactional
    public NotificationResponse cancelNotification(UUID notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotificationException(
                        "Notification not found: " + notificationId));

        if (notification.getStatus() != NotificationStatus.SCHEDULED &&
                notification.getStatus() != NotificationStatus.QUEUED) {
            throw new NotificationException(
                    "Cannot cancel notification in status: " + notification.getStatus());
        }

        notification.setStatus(NotificationStatus.CANCELLED);
        notification = notificationRepository.save(notification);

        log.info("Notification cancelled: {}", notificationId);
        return mapToResponse(notification);
    }

    /**
     * Update notification status (called by workers).
     * 
     * @param notificationId Notification ID
     * @param status New status
     * @param externalId External message ID from provider
     * @param failureReason Failure reason if failed
     */
    @Transactional
    public void updateStatus(
            UUID notificationId, 
            NotificationStatus status, 
            String externalId,
            String failureReason) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotificationException(
                        "Notification not found: " + notificationId));

        notification.setStatus(status);
        
        switch (status) {
            case SENT -> notification.markSent(externalId);
            case DELIVERED -> notification.markDelivered();
            case FAILED -> {
                notification.markFailed(failureReason);
                notificationFailedCounter.increment();
            }
            case READ -> notification.setReadAt(Instant.now());
        }

        notificationRepository.save(notification);
        log.debug("Notification {} status updated to {}", notificationId, status);
    }

    // ========================================================================
    // Private Helper Methods
    // ========================================================================

    private void checkRateLimits(String userId, NotificationChannel channel) {
        if (!rateLimitService.checkUserRateLimit(userId)) {
            throw new RateLimitExceededException(
                    "User rate limit exceeded for: " + userId);
        }
        if (!rateLimitService.checkChannelRateLimit(channel)) {
            throw new RateLimitExceededException(
                    "Channel rate limit exceeded for: " + channel);
        }
    }

    private Notification buildNotification(NotificationRequest request) {
        return Notification.builder()
                .userId(request.getUserId())
                .channel(request.getChannel())
                .templateId(request.getTemplateId())
                .priority(request.getPriority())
                .data(request.getData())
                .metadata(request.getMetadata())
                .recipientEmail(request.getRecipientEmail())
                .recipientPhone(request.getRecipientPhone())
                .recipientDeviceToken(request.getRecipientDeviceToken())
                .scheduledAt(request.getScheduledAt())
                .idempotencyKey(request.getIdempotencyKey())
                .retryCount(0)
                .build();
    }

    private NotificationResponse mapToResponse(Notification notification) {
        return NotificationResponse.builder()
                .notificationId(notification.getId())
                .userId(notification.getUserId())
                .channel(notification.getChannel())
                .status(notification.getStatus())
                .priority(notification.getPriority())
                .templateId(notification.getTemplateId())
                .metadata(notification.getMetadata())
                .externalMessageId(notification.getExternalMessageId())
                .retryCount(notification.getRetryCount())
                .failureReason(notification.getFailureReason())
                .scheduledAt(notification.getScheduledAt())
                .sentAt(notification.getSentAt())
                .deliveredAt(notification.getDeliveredAt())
                .readAt(notification.getReadAt())
                .createdAt(notification.getCreatedAt())
                .estimatedDelivery(calculateEstimatedDelivery(notification))
                .build();
    }

    private Instant calculateEstimatedDelivery(Notification notification) {
        if (notification.getScheduledAt() != null) {
            return notification.getScheduledAt().plusSeconds(10);
        }
        return Instant.now().plusSeconds(5);
    }
}

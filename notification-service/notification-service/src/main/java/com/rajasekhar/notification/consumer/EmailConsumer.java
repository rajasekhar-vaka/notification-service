package com.rajasekhar.notification.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rajasekhar.notification.model.Notification;
import com.rajasekhar.notification.model.NotificationStatus;
import com.rajasekhar.notification.producer.NotificationProducer;
import com.rajasekhar.notification.service.EmailService;
import com.rajasekhar.notification.service.NotificationService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * Kafka consumer for processing email notifications.
 * 
 * Consumes from the notifications.email topic and delivers emails via AWS SES.
 * Implements retry logic with exponential backoff for transient failures.
 * 
 * @author Rajasekhar Reddy Vaka
 */
@Component
@Slf4j
public class EmailConsumer {

    private final EmailService emailService;
    private final NotificationService notificationService;
    private final NotificationProducer notificationProducer;
    private final ObjectMapper objectMapper;

    @Value("${notification.retry.max-attempts:3}")
    private int maxRetryAttempts;

    // Metrics
    private final Counter emailsProcessedCounter;
    private final Counter emailsFailedCounter;
    private final Timer emailProcessingTimer;

    public EmailConsumer(
            EmailService emailService,
            NotificationService notificationService,
            NotificationProducer notificationProducer,
            ObjectMapper objectMapper,
            MeterRegistry meterRegistry) {
        this.emailService = emailService;
        this.notificationService = notificationService;
        this.notificationProducer = notificationProducer;
        this.objectMapper = objectMapper;
        
        this.emailsProcessedCounter = Counter.builder("email.consumer.processed")
                .description("Total emails processed by consumer")
                .register(meterRegistry);
        this.emailsFailedCounter = Counter.builder("email.consumer.failed")
                .description("Total emails failed in consumer")
                .register(meterRegistry);
        this.emailProcessingTimer = Timer.builder("email.consumer.processing.time")
                .description("Email processing time in consumer")
                .register(meterRegistry);
    }

    /**
     * Process email notifications from Kafka.
     * 
     * @param record Kafka consumer record
     * @param acknowledgment Manual acknowledgment for commit control
     */
    @KafkaListener(
            topics = "${notification.kafka.topic-prefix:notifications}.email",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumeEmailNotification(
            ConsumerRecord<String, String> record,
            Acknowledgment acknowledgment) {
        
        emailProcessingTimer.record(() -> {
            log.info("Received email notification from partition {} offset {}", 
                    record.partition(), record.offset());

            Notification notification = null;
            
            try {
                // Deserialize notification
                notification = objectMapper.readValue(record.value(), Notification.class);
                
                log.debug("Processing email notification: {}", notification.getId());

                // Update status to processing
                notificationService.updateStatus(
                        notification.getId(),
                        NotificationStatus.PROCESSING,
                        null,
                        null
                );

                // Send email via SES
                String messageId = emailService.sendEmail(notification);

                // Update status to sent
                notificationService.updateStatus(
                        notification.getId(),
                        NotificationStatus.SENT,
                        messageId,
                        null
                );

                emailsProcessedCounter.increment();
                log.info("Email notification {} sent successfully. SES MessageId: {}", 
                        notification.getId(), messageId);

                // Acknowledge the message
                acknowledgment.acknowledge();

            } catch (Exception e) {
                emailsFailedCounter.increment();
                log.error("Failed to process email notification: {}", e.getMessage(), e);

                if (notification != null) {
                    handleFailure(notification, e);
                }

                // Still acknowledge to avoid infinite loop
                // Failed messages go to retry queue or DLQ
                acknowledgment.acknowledge();
            }
        });
    }

    /**
     * Handle notification failure with retry logic.
     * 
     * @param notification Failed notification
     * @param exception Exception that caused failure
     */
    private void handleFailure(Notification notification, Exception exception) {
        int currentRetry = notification.getRetryCount() != null ? notification.getRetryCount() : 0;

        if (currentRetry < maxRetryAttempts) {
            // Queue for retry
            notification.incrementRetry();
            notificationProducer.sendForRetry(notification, currentRetry + 1);
            
            notificationService.updateStatus(
                    notification.getId(),
                    NotificationStatus.RETRYING,
                    null,
                    exception.getMessage()
            );
            
            log.info("Email notification {} queued for retry (attempt {}/{})", 
                    notification.getId(), currentRetry + 1, maxRetryAttempts);
        } else {
            // Max retries exceeded, send to DLQ
            notificationProducer.sendToDeadLetterQueue(notification, exception.getMessage());
            
            notificationService.updateStatus(
                    notification.getId(),
                    NotificationStatus.FAILED,
                    null,
                    "Max retries exceeded: " + exception.getMessage()
            );
            
            log.error("Email notification {} failed permanently after {} attempts", 
                    notification.getId(), maxRetryAttempts);
        }
    }

    /**
     * Process retry queue notifications with exponential backoff.
     */
    @KafkaListener(
            topics = "${notification.kafka.topic-prefix:notifications}.retry",
            groupId = "${spring.kafka.consumer.group-id}-retry",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumeRetryNotification(
            ConsumerRecord<String, String> record,
            Acknowledgment acknowledgment) {
        
        try {
            Notification notification = objectMapper.readValue(record.value(), Notification.class);
            
            // Calculate backoff delay
            int retryCount = notification.getRetryCount() != null ? notification.getRetryCount() : 1;
            long backoffMs = calculateBackoff(retryCount);
            
            log.info("Processing retry for notification {} (attempt {}), backoff: {}ms", 
                    notification.getId(), retryCount, backoffMs);

            // Apply backoff delay
            Thread.sleep(backoffMs);

            // Attempt to send again
            String messageId = emailService.sendEmail(notification);
            
            notificationService.updateStatus(
                    notification.getId(),
                    NotificationStatus.SENT,
                    messageId,
                    null
            );
            
            emailsProcessedCounter.increment();
            log.info("Retry successful for notification {}", notification.getId());

        } catch (Exception e) {
            log.error("Retry failed for notification: {}", e.getMessage());
            // Let the main consumer handle retry logic
        } finally {
            acknowledgment.acknowledge();
        }
    }

    /**
     * Calculate exponential backoff delay.
     * 
     * @param retryCount Current retry attempt
     * @return Delay in milliseconds
     */
    private long calculateBackoff(int retryCount) {
        // Exponential backoff: 1s, 2s, 4s, 8s, etc. with max of 60s
        long baseDelay = 1000L;
        long maxDelay = 60000L;
        long delay = baseDelay * (long) Math.pow(2, retryCount - 1);
        return Math.min(delay, maxDelay);
    }
}

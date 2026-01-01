package com.rajasekhar.notification.producer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rajasekhar.notification.exception.NotificationException;
import com.rajasekhar.notification.model.Notification;
import com.rajasekhar.notification.model.NotificationChannel;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

/**
 * Kafka producer for publishing notifications to channel-specific topics.
 * 
 * Routes notifications to the appropriate topic based on channel:
 * - notifications.email
 * - notifications.sms
 * - notifications.push
 * - notifications.in-app
 * 
 * @author Rajasekhar Reddy Vaka
 */
@Component
@Slf4j
public class NotificationProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    
    @Value("${notification.kafka.topic-prefix:notifications}")
    private String topicPrefix;

    // Metrics
    private final Counter messagesSentCounter;
    private final Counter messagesFailedCounter;

    public NotificationProducer(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            MeterRegistry meterRegistry) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        
        this.messagesSentCounter = Counter.builder("kafka.messages.sent")
                .description("Total Kafka messages sent")
                .register(meterRegistry);
        this.messagesFailedCounter = Counter.builder("kafka.messages.failed")
                .description("Total Kafka messages failed")
                .register(meterRegistry);
    }

    /**
     * Send a notification to the appropriate Kafka topic.
     * 
     * @param notification Notification to send
     * @return CompletableFuture with send result
     */
    public CompletableFuture<SendResult<String, String>> sendNotification(Notification notification) {
        String topic = getTopicForChannel(notification.getChannel());
        String key = notification.getUserId(); // Partition by user for ordering
        
        try {
            String payload = objectMapper.writeValueAsString(notification);
            
            ProducerRecord<String, String> record = new ProducerRecord<>(topic, key, payload);
            
            // Add headers for tracing and routing
            record.headers()
                    .add(new RecordHeader("notificationId", 
                            notification.getId().toString().getBytes(StandardCharsets.UTF_8)))
                    .add(new RecordHeader("channel", 
                            notification.getChannel().name().getBytes(StandardCharsets.UTF_8)))
                    .add(new RecordHeader("priority", 
                            notification.getPriority().name().getBytes(StandardCharsets.UTF_8)));

            log.debug("Sending notification {} to topic {}", notification.getId(), topic);
            
            CompletableFuture<SendResult<String, String>> future = kafkaTemplate.send(record);
            
            future.whenComplete((result, ex) -> {
                if (ex != null) {
                    messagesFailedCounter.increment();
                    log.error("Failed to send notification {} to Kafka: {}", 
                            notification.getId(), ex.getMessage());
                } else {
                    messagesSentCounter.increment();
                    log.debug("Notification {} sent to partition {} with offset {}", 
                            notification.getId(),
                            result.getRecordMetadata().partition(),
                            result.getRecordMetadata().offset());
                }
            });
            
            return future;
            
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize notification: {}", e.getMessage());
            throw new NotificationException("Failed to serialize notification", e);
        }
    }

    /**
     * Send a notification to the Dead Letter Queue.
     * 
     * @param notification Failed notification
     * @param errorMessage Error message
     */
    public void sendToDeadLetterQueue(Notification notification, String errorMessage) {
        String topic = topicPrefix + ".dlq";
        String key = notification.getId().toString();
        
        try {
            String payload = objectMapper.writeValueAsString(notification);
            
            ProducerRecord<String, String> record = new ProducerRecord<>(topic, key, payload);
            record.headers()
                    .add(new RecordHeader("errorMessage", 
                            errorMessage.getBytes(StandardCharsets.UTF_8)))
                    .add(new RecordHeader("originalTopic", 
                            getTopicForChannel(notification.getChannel())
                                    .getBytes(StandardCharsets.UTF_8)));

            kafkaTemplate.send(record);
            log.warn("Notification {} sent to DLQ: {}", notification.getId(), errorMessage);
            
        } catch (JsonProcessingException e) {
            log.error("Failed to send notification to DLQ: {}", e.getMessage());
        }
    }

    /**
     * Send a notification for retry with delay.
     * 
     * @param notification Notification to retry
     * @param retryCount Current retry count
     */
    public void sendForRetry(Notification notification, int retryCount) {
        String topic = topicPrefix + ".retry";
        String key = notification.getUserId();
        
        try {
            String payload = objectMapper.writeValueAsString(notification);
            
            ProducerRecord<String, String> record = new ProducerRecord<>(topic, key, payload);
            record.headers()
                    .add(new RecordHeader("retryCount", 
                            String.valueOf(retryCount).getBytes(StandardCharsets.UTF_8)))
                    .add(new RecordHeader("originalChannel", 
                            notification.getChannel().name().getBytes(StandardCharsets.UTF_8)));

            kafkaTemplate.send(record);
            log.info("Notification {} queued for retry (attempt {})", 
                    notification.getId(), retryCount);
            
        } catch (JsonProcessingException e) {
            log.error("Failed to queue notification for retry: {}", e.getMessage());
        }
    }

    /**
     * Get the Kafka topic for a notification channel.
     */
    private String getTopicForChannel(NotificationChannel channel) {
        return switch (channel) {
            case EMAIL -> topicPrefix + ".email";
            case SMS -> topicPrefix + ".sms";
            case PUSH -> topicPrefix + ".push";
            case IN_APP -> topicPrefix + ".in-app";
            case WEBHOOK -> topicPrefix + ".webhook";
        };
    }
}

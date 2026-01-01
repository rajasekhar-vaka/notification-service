package com.rajasekhar.notification.service;

import com.rajasekhar.notification.dto.NotificationRequest;
import com.rajasekhar.notification.dto.NotificationResponse;
import com.rajasekhar.notification.exception.NotificationException;
import com.rajasekhar.notification.exception.RateLimitExceededException;
import com.rajasekhar.notification.model.*;
import com.rajasekhar.notification.producer.NotificationProducer;
import com.rajasekhar.notification.repository.NotificationRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for NotificationService.
 * 
 * @author Rajasekhar Reddy Vaka
 */
@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationProducer notificationProducer;

    @Mock
    private TemplateService templateService;

    @Mock
    private RateLimitService rateLimitService;

    @Mock
    private UserPreferenceService userPreferenceService;

    private MeterRegistry meterRegistry;
    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        notificationService = new NotificationService(
                notificationRepository,
                notificationProducer,
                templateService,
                rateLimitService,
                userPreferenceService,
                meterRegistry
        );
    }

    @Test
    @DisplayName("Should create notification successfully")
    void shouldCreateNotificationSuccessfully() {
        // Given
        NotificationRequest request = createValidRequest();
        Template template = createTemplate();
        Notification savedNotification = createNotification();

        when(templateService.getTemplate(request.getTemplateId()))
                .thenReturn(Optional.of(template));
        when(rateLimitService.checkUserRateLimit(request.getUserId()))
                .thenReturn(true);
        when(rateLimitService.checkChannelRateLimit(request.getChannel()))
                .thenReturn(true);
        when(userPreferenceService.canSendNotification(request.getUserId(), request.getChannel()))
                .thenReturn(true);
        when(notificationRepository.save(any(Notification.class)))
                .thenReturn(savedNotification);

        // When
        NotificationResponse response = notificationService.createNotification(request);

        // Then
        assertThat(response).isNotNull();
        assertThat(response.getNotificationId()).isEqualTo(savedNotification.getId());
        assertThat(response.getStatus()).isEqualTo(NotificationStatus.QUEUED);
        
        verify(notificationProducer).sendNotification(any(Notification.class));
        verify(notificationRepository).save(any(Notification.class));
    }

    @Test
    @DisplayName("Should return existing notification for duplicate idempotency key")
    void shouldReturnExistingNotificationForDuplicateIdempotencyKey() {
        // Given
        NotificationRequest request = createValidRequest();
        request.setIdempotencyKey("unique-key-123");
        
        Notification existingNotification = createNotification();
        existingNotification.setIdempotencyKey("unique-key-123");

        when(notificationRepository.findByIdempotencyKey("unique-key-123"))
                .thenReturn(Optional.of(existingNotification));

        // When
        NotificationResponse response = notificationService.createNotification(request);

        // Then
        assertThat(response.getNotificationId()).isEqualTo(existingNotification.getId());
        
        verify(notificationRepository, never()).save(any());
        verify(notificationProducer, never()).sendNotification(any());
    }

    @Test
    @DisplayName("Should throw exception when template not found")
    void shouldThrowExceptionWhenTemplateNotFound() {
        // Given
        NotificationRequest request = createValidRequest();

        when(templateService.getTemplate(request.getTemplateId()))
                .thenReturn(Optional.empty());

        // When/Then
        assertThatThrownBy(() -> notificationService.createNotification(request))
                .isInstanceOf(NotificationException.class)
                .hasMessageContaining("Template not found");
    }

    @Test
    @DisplayName("Should throw exception when user rate limit exceeded")
    void shouldThrowExceptionWhenUserRateLimitExceeded() {
        // Given
        NotificationRequest request = createValidRequest();
        Template template = createTemplate();

        when(templateService.getTemplate(request.getTemplateId()))
                .thenReturn(Optional.of(template));
        when(rateLimitService.checkUserRateLimit(request.getUserId()))
                .thenReturn(false);

        // When/Then
        assertThatThrownBy(() -> notificationService.createNotification(request))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("User rate limit exceeded");
    }

    @Test
    @DisplayName("Should throw exception when channel rate limit exceeded")
    void shouldThrowExceptionWhenChannelRateLimitExceeded() {
        // Given
        NotificationRequest request = createValidRequest();
        Template template = createTemplate();

        when(templateService.getTemplate(request.getTemplateId()))
                .thenReturn(Optional.of(template));
        when(rateLimitService.checkUserRateLimit(request.getUserId()))
                .thenReturn(true);
        when(rateLimitService.checkChannelRateLimit(request.getChannel()))
                .thenReturn(false);

        // When/Then
        assertThatThrownBy(() -> notificationService.createNotification(request))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("Channel rate limit exceeded");
    }

    @Test
    @DisplayName("Should throw exception when user opted out")
    void shouldThrowExceptionWhenUserOptedOut() {
        // Given
        NotificationRequest request = createValidRequest();
        Template template = createTemplate();

        when(templateService.getTemplate(request.getTemplateId()))
                .thenReturn(Optional.of(template));
        when(rateLimitService.checkUserRateLimit(request.getUserId()))
                .thenReturn(true);
        when(rateLimitService.checkChannelRateLimit(request.getChannel()))
                .thenReturn(true);
        when(userPreferenceService.canSendNotification(request.getUserId(), request.getChannel()))
                .thenReturn(false);

        // When/Then
        assertThatThrownBy(() -> notificationService.createNotification(request))
                .isInstanceOf(NotificationException.class)
                .hasMessageContaining("opted out");
    }

    @Test
    @DisplayName("Should skip rate limit check for CRITICAL priority")
    void shouldSkipRateLimitCheckForCriticalPriority() {
        // Given
        NotificationRequest request = createValidRequest();
        request.setPriority(NotificationPriority.CRITICAL);
        
        Template template = createTemplate();
        Notification savedNotification = createNotification();

        when(templateService.getTemplate(request.getTemplateId()))
                .thenReturn(Optional.of(template));
        when(userPreferenceService.canSendNotification(request.getUserId(), request.getChannel()))
                .thenReturn(true);
        when(notificationRepository.save(any(Notification.class)))
                .thenReturn(savedNotification);

        // When
        notificationService.createNotification(request);

        // Then
        verify(rateLimitService, never()).checkUserRateLimit(any());
        verify(rateLimitService, never()).checkChannelRateLimit(any());
    }

    @Test
    @DisplayName("Should get notification by ID")
    void shouldGetNotificationById() {
        // Given
        UUID notificationId = UUID.randomUUID();
        Notification notification = createNotification();
        notification.setId(notificationId);

        when(notificationRepository.findById(notificationId))
                .thenReturn(Optional.of(notification));

        // When
        NotificationResponse response = notificationService.getNotification(notificationId);

        // Then
        assertThat(response.getNotificationId()).isEqualTo(notificationId);
    }

    @Test
    @DisplayName("Should throw exception when notification not found")
    void shouldThrowExceptionWhenNotificationNotFound() {
        // Given
        UUID notificationId = UUID.randomUUID();

        when(notificationRepository.findById(notificationId))
                .thenReturn(Optional.empty());

        // When/Then
        assertThatThrownBy(() -> notificationService.getNotification(notificationId))
                .isInstanceOf(NotificationException.class)
                .hasMessageContaining("Notification not found");
    }

    // Helper methods

    private NotificationRequest createValidRequest() {
        return NotificationRequest.builder()
                .userId("user_123")
                .channel(NotificationChannel.EMAIL)
                .templateId("welcome_email")
                .priority(NotificationPriority.NORMAL)
                .data(Map.of("userName", "John Doe"))
                .recipientEmail("john@example.com")
                .build();
    }

    private Template createTemplate() {
        Template template = new Template();
        template.setId(UUID.randomUUID());
        template.setName("welcome_email");
        template.setChannel(NotificationChannel.EMAIL);
        template.setSubject("Welcome {{userName}}!");
        template.setBody("<h1>Welcome {{userName}}!</h1>");
        template.setActive(true);
        return template;
    }

    private Notification createNotification() {
        return Notification.builder()
                .id(UUID.randomUUID())
                .userId("user_123")
                .channel(NotificationChannel.EMAIL)
                .status(NotificationStatus.QUEUED)
                .priority(NotificationPriority.NORMAL)
                .templateId("welcome_email")
                .recipientEmail("john@example.com")
                .retryCount(0)
                .build();
    }
}

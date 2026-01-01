package com.rajasekhar.notification.service;

import com.rajasekhar.notification.exception.NotificationException;
import com.rajasekhar.notification.model.Notification;
import com.rajasekhar.notification.model.Template;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.ses.SesClient;
import software.amazon.awssdk.services.ses.model.*;

import java.util.Map;

/**
 * Email delivery service using AWS SES.
 * 
 * Features:
 * - HTML and plain text email support
 * - Template rendering with Handlebars
 * - Circuit breaker for fault tolerance
 * - Automatic retries with exponential backoff
 * - Delivery tracking via SNS notifications
 * 
 * @author Rajasekhar Reddy Vaka
 */
@Service
@Slf4j
public class EmailService {

    private final SesClient sesClient;
    private final TemplateService templateService;
    
    @Value("${notification.channels.email.from-address}")
    private String fromAddress;
    
    @Value("${aws.ses.configuration-set:}")
    private String configurationSet;

    // Metrics
    private final Counter emailSentCounter;
    private final Counter emailFailedCounter;
    private final Timer emailDeliveryTimer;

    public EmailService(
            SesClient sesClient,
            TemplateService templateService,
            MeterRegistry meterRegistry) {
        this.sesClient = sesClient;
        this.templateService = templateService;
        
        this.emailSentCounter = Counter.builder("email.sent")
                .description("Total emails sent")
                .register(meterRegistry);
        this.emailFailedCounter = Counter.builder("email.failed")
                .description("Total emails failed")
                .register(meterRegistry);
        this.emailDeliveryTimer = Timer.builder("email.delivery.time")
                .description("Email delivery time")
                .register(meterRegistry);
    }

    /**
     * Send an email notification.
     * 
     * @param notification Notification to send
     * @return AWS SES message ID
     * @throws NotificationException if sending fails
     */
    @CircuitBreaker(name = "emailService", fallbackMethod = "sendEmailFallback")
    @Retry(name = "emailService")
    public String sendEmail(Notification notification) {
        return emailDeliveryTimer.record(() -> {
            log.info("Sending email notification: {}", notification.getId());

            try {
                // Get and render template
                Template template = templateService.getTemplate(notification.getTemplateId())
                        .orElseThrow(() -> new NotificationException(
                                "Template not found: " + notification.getTemplateId()));

                String renderedSubject = templateService.renderTemplate(
                        template.getSubject(), notification.getData());
                String renderedBody = templateService.renderTemplate(
                        template.getBody(), notification.getData());
                String renderedPlainText = template.getPlainTextBody() != null
                        ? templateService.renderTemplate(template.getPlainTextBody(), notification.getData())
                        : stripHtml(renderedBody);

                // Build email content
                Content subjectContent = Content.builder()
                        .data(renderedSubject)
                        .charset("UTF-8")
                        .build();

                Content htmlContent = Content.builder()
                        .data(renderedBody)
                        .charset("UTF-8")
                        .build();

                Content textContent = Content.builder()
                        .data(renderedPlainText)
                        .charset("UTF-8")
                        .build();

                Body body = Body.builder()
                        .html(htmlContent)
                        .text(textContent)
                        .build();

                Message message = Message.builder()
                        .subject(subjectContent)
                        .body(body)
                        .build();

                // Build destination
                Destination destination = Destination.builder()
                        .toAddresses(notification.getRecipientEmail())
                        .build();

                // Build request
                SendEmailRequest.Builder requestBuilder = SendEmailRequest.builder()
                        .source(fromAddress)
                        .destination(destination)
                        .message(message);

                // Add configuration set for tracking if configured
                if (configurationSet != null && !configurationSet.isEmpty()) {
                    requestBuilder.configurationSetName(configurationSet);
                }

                // Add custom headers for tracking
                requestBuilder.tags(
                        MessageTag.builder()
                                .name("NotificationId")
                                .value(notification.getId().toString())
                                .build(),
                        MessageTag.builder()
                                .name("UserId")
                                .value(notification.getUserId())
                                .build()
                );

                // Send email
                SendEmailResponse response = sesClient.sendEmail(requestBuilder.build());
                
                emailSentCounter.increment();
                log.info("Email sent successfully. MessageId: {}", response.messageId());
                
                return response.messageId();

            } catch (SesException e) {
                emailFailedCounter.increment();
                log.error("Failed to send email: {}", e.getMessage(), e);
                throw new NotificationException("Email delivery failed: " + e.getMessage(), e);
            }
        });
    }

    /**
     * Fallback method when circuit breaker is open.
     */
    public String sendEmailFallback(Notification notification, Throwable t) {
        log.warn("Email service circuit breaker open, queueing for retry: {}", 
                notification.getId());
        emailFailedCounter.increment();
        throw new NotificationException(
                "Email service temporarily unavailable. Notification queued for retry.", t);
    }

    /**
     * Verify an email address with SES.
     * 
     * @param email Email address to verify
     */
    public void verifyEmailAddress(String email) {
        try {
            VerifyEmailAddressRequest request = VerifyEmailAddressRequest.builder()
                    .emailAddress(email)
                    .build();
            sesClient.verifyEmailAddress(request);
            log.info("Verification email sent to: {}", email);
        } catch (SesException e) {
            log.error("Failed to send verification email: {}", e.getMessage());
            throw new NotificationException("Failed to verify email address", e);
        }
    }

    /**
     * Get email sending statistics.
     * 
     * @return SES sending statistics
     */
    public GetSendStatisticsResponse getStatistics() {
        return sesClient.getSendStatistics();
    }

    /**
     * Check if an email address is verified.
     * 
     * @param email Email address to check
     * @return true if verified
     */
    public boolean isEmailVerified(String email) {
        try {
            GetIdentityVerificationAttributesRequest request = 
                    GetIdentityVerificationAttributesRequest.builder()
                            .identities(email)
                            .build();
            GetIdentityVerificationAttributesResponse response = 
                    sesClient.getIdentityVerificationAttributes(request);
            
            return response.verificationAttributes().containsKey(email) &&
                    response.verificationAttributes().get(email)
                            .verificationStatus() == VerificationStatus.SUCCESS;
        } catch (SesException e) {
            log.error("Failed to check email verification status: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Strip HTML tags from content for plain text version.
     */
    private String stripHtml(String html) {
        return html.replaceAll("<[^>]*>", "")
                .replaceAll("&nbsp;", " ")
                .replaceAll("&amp;", "&")
                .replaceAll("&lt;", "<")
                .replaceAll("&gt;", ">")
                .trim();
    }
}

package com.rajasekhar.notification.model;

/**
 * Notification lifecycle status.
 */
public enum NotificationStatus {
    PENDING,      // Created, waiting to be processed
    QUEUED,       // Added to message queue
    PROCESSING,   // Being processed by worker
    SENT,         // Sent to delivery provider
    DELIVERED,    // Confirmed delivered to recipient
    READ,         // Opened/read by recipient
    FAILED,       // Delivery failed permanently
    RETRYING,     // Failed, will retry
    CANCELLED,    // Cancelled before delivery
    SCHEDULED     // Scheduled for future delivery
}

package com.rajasekhar.notification.model;

/**
 * Notification priority levels.
 * 
 * Higher priority notifications are processed first and may bypass rate limits.
 */
public enum NotificationPriority {
    LOW,      // Batch processing, can be delayed
    NORMAL,   // Standard processing
    HIGH,     // Priority processing
    CRITICAL  // Immediate processing, bypass rate limits
}

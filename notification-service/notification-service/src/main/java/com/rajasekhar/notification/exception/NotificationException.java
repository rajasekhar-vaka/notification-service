package com.rajasekhar.notification.exception;

/**
 * Base exception for notification service errors.
 * 
 * @author Rajasekhar Reddy Vaka
 */
public class NotificationException extends RuntimeException {

    public NotificationException(String message) {
        super(message);
    }

    public NotificationException(String message, Throwable cause) {
        super(message, cause);
    }
}

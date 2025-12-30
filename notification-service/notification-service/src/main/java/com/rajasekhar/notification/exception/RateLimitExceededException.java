package com.rajasekhar.notification.exception;

/**
 * Exception thrown when rate limit is exceeded.
 * 
 * @author Rajasekhar Reddy Vaka
 */
public class RateLimitExceededException extends NotificationException {

    public RateLimitExceededException(String message) {
        super(message);
    }
}

package com.rajasekhar.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Real-Time Notification Service Application
 * 
 * A high-performance, scalable notification service for delivering
 * millions of notifications across multiple channels with guaranteed delivery.
 * 
 * @author Rajasekhar Reddy Vaka
 */
@SpringBootApplication
@EnableAsync
@EnableScheduling
public class NotificationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }
}

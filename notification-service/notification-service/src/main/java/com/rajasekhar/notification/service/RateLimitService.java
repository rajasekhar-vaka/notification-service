package com.rajasekhar.notification.service;

import com.rajasekhar.notification.model.NotificationChannel;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.TimeUnit;

/**
 * Rate limiting service using Redis for distributed rate limiting.
 * 
 * Implements sliding window rate limiting with configurable limits
 * per user and per channel.
 * 
 * @author Rajasekhar Reddy Vaka
 */
@Service
@Slf4j
public class RateLimitService {

    private final RedissonClient redissonClient;

    @Value("${notification.rate-limit.per-user-per-hour:100}")
    private int perUserPerHourLimit;

    @Value("${notification.rate-limit.per-channel-per-day:10000}")
    private int perChannelPerDayLimit;

    private static final String USER_RATE_LIMIT_KEY = "rate_limit:user:%s:hour:%s";
    private static final String CHANNEL_RATE_LIMIT_KEY = "rate_limit:channel:%s:day:%s";

    public RateLimitService(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    /**
     * Check if user is within rate limit.
     * Uses sliding window counter pattern.
     * 
     * @param userId User ID to check
     * @return true if within limit, false if exceeded
     */
    public boolean checkUserRateLimit(String userId) {
        String currentHour = getCurrentHourKey();
        String key = String.format(USER_RATE_LIMIT_KEY, userId, currentHour);
        
        return checkAndIncrement(key, perUserPerHourLimit, 1, TimeUnit.HOURS);
    }

    /**
     * Check if channel is within daily rate limit.
     * 
     * @param channel Notification channel to check
     * @return true if within limit, false if exceeded
     */
    public boolean checkChannelRateLimit(NotificationChannel channel) {
        String currentDay = getCurrentDayKey();
        String key = String.format(CHANNEL_RATE_LIMIT_KEY, channel.name(), currentDay);
        
        return checkAndIncrement(key, perChannelPerDayLimit, 24, TimeUnit.HOURS);
    }

    /**
     * Get remaining quota for a user.
     * 
     * @param userId User ID
     * @return Remaining notifications allowed this hour
     */
    public int getUserRemainingQuota(String userId) {
        String currentHour = getCurrentHourKey();
        String key = String.format(USER_RATE_LIMIT_KEY, userId, currentHour);
        
        RAtomicLong counter = redissonClient.getAtomicLong(key);
        long current = counter.get();
        
        return Math.max(0, perUserPerHourLimit - (int) current);
    }

    /**
     * Get remaining quota for a channel.
     * 
     * @param channel Notification channel
     * @return Remaining notifications allowed today
     */
    public int getChannelRemainingQuota(NotificationChannel channel) {
        String currentDay = getCurrentDayKey();
        String key = String.format(CHANNEL_RATE_LIMIT_KEY, channel.name(), currentDay);
        
        RAtomicLong counter = redissonClient.getAtomicLong(key);
        long current = counter.get();
        
        return Math.max(0, perChannelPerDayLimit - (int) current);
    }

    /**
     * Reset rate limit for a user (admin function).
     * 
     * @param userId User ID to reset
     */
    public void resetUserRateLimit(String userId) {
        String currentHour = getCurrentHourKey();
        String key = String.format(USER_RATE_LIMIT_KEY, userId, currentHour);
        
        redissonClient.getAtomicLong(key).delete();
        log.info("Rate limit reset for user: {}", userId);
    }

    /**
     * Check rate limit using sliding window and increment if allowed.
     * 
     * @param key Redis key
     * @param limit Maximum allowed
     * @param ttl Time-to-live value
     * @param ttlUnit Time-to-live unit
     * @return true if within limit
     */
    private boolean checkAndIncrement(String key, int limit, long ttl, TimeUnit ttlUnit) {
        RAtomicLong counter = redissonClient.getAtomicLong(key);
        
        long current = counter.incrementAndGet();
        
        // Set expiry on first increment
        if (current == 1) {
            counter.expire(Duration.of(ttl, toChronoUnit(ttlUnit)));
        }
        
        if (current > limit) {
            // Rollback increment since we're over limit
            counter.decrementAndGet();
            log.warn("Rate limit exceeded for key: {}, current: {}, limit: {}", 
                    key, current, limit);
            return false;
        }
        
        return true;
    }

    /**
     * Get current hour key for rate limiting.
     */
    private String getCurrentHourKey() {
        return String.valueOf(Instant.now().truncatedTo(ChronoUnit.HOURS).toEpochMilli());
    }

    /**
     * Get current day key for rate limiting.
     */
    private String getCurrentDayKey() {
        return String.valueOf(Instant.now().truncatedTo(ChronoUnit.DAYS).toEpochMilli());
    }

    /**
     * Convert TimeUnit to ChronoUnit.
     */
    private ChronoUnit toChronoUnit(TimeUnit timeUnit) {
        return switch (timeUnit) {
            case SECONDS -> ChronoUnit.SECONDS;
            case MINUTES -> ChronoUnit.MINUTES;
            case HOURS -> ChronoUnit.HOURS;
            case DAYS -> ChronoUnit.DAYS;
            default -> ChronoUnit.SECONDS;
        };
    }
}

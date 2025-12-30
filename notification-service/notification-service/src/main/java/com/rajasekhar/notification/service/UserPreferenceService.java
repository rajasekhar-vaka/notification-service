package com.rajasekhar.notification.service;

import com.rajasekhar.notification.model.NotificationChannel;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Service for managing user notification preferences.
 * 
 * Handles:
 * - Channel opt-in/opt-out
 * - Quiet hours configuration
 * - Notification frequency preferences
 * 
 * @author Rajasekhar Reddy Vaka
 */
@Service
@Slf4j
public class UserPreferenceService {

    private final RedissonClient redissonClient;
    
    private static final String PREFERENCES_KEY = "user_preferences:%s";
    private static final String OPTED_OUT_CHANNELS = "opted_out_channels";
    private static final String QUIET_HOURS_START = "quiet_hours_start";
    private static final String QUIET_HOURS_END = "quiet_hours_end";

    public UserPreferenceService(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    /**
     * Check if a notification can be sent to a user.
     * 
     * @param userId User ID
     * @param channel Notification channel
     * @return true if notification can be sent
     */
    public boolean canSendNotification(String userId, NotificationChannel channel) {
        // Check if user has opted out of this channel
        if (isOptedOut(userId, channel)) {
            log.debug("User {} has opted out of {} notifications", userId, channel);
            return false;
        }

        // Check quiet hours (only for non-critical channels)
        if (channel != NotificationChannel.IN_APP && isQuietHours(userId)) {
            log.debug("User {} is in quiet hours", userId);
            return false;
        }

        return true;
    }

    /**
     * Check if user has opted out of a channel.
     * 
     * @param userId User ID
     * @param channel Channel to check
     * @return true if opted out
     */
    public boolean isOptedOut(String userId, NotificationChannel channel) {
        RMap<String, Object> preferences = getPreferencesMap(userId);
        Object optedOutChannels = preferences.get(OPTED_OUT_CHANNELS);
        
        if (optedOutChannels instanceof Set) {
            return ((Set<?>) optedOutChannels).contains(channel.name());
        }
        return false;
    }

    /**
     * Opt user out of a notification channel.
     * 
     * @param userId User ID
     * @param channel Channel to opt out of
     */
    public void optOut(String userId, NotificationChannel channel) {
        RMap<String, Object> preferences = getPreferencesMap(userId);
        
        @SuppressWarnings("unchecked")
        Set<String> optedOut = (Set<String>) preferences.getOrDefault(
                OPTED_OUT_CHANNELS, new java.util.HashSet<>());
        optedOut.add(channel.name());
        preferences.put(OPTED_OUT_CHANNELS, optedOut);
        
        log.info("User {} opted out of {} notifications", userId, channel);
    }

    /**
     * Opt user back into a notification channel.
     * 
     * @param userId User ID
     * @param channel Channel to opt into
     */
    public void optIn(String userId, NotificationChannel channel) {
        RMap<String, Object> preferences = getPreferencesMap(userId);
        
        @SuppressWarnings("unchecked")
        Set<String> optedOut = (Set<String>) preferences.get(OPTED_OUT_CHANNELS);
        if (optedOut != null) {
            optedOut.remove(channel.name());
            preferences.put(OPTED_OUT_CHANNELS, optedOut);
        }
        
        log.info("User {} opted into {} notifications", userId, channel);
    }

    /**
     * Check if current time is within user's quiet hours.
     * 
     * @param userId User ID
     * @return true if in quiet hours
     */
    public boolean isQuietHours(String userId) {
        RMap<String, Object> preferences = getPreferencesMap(userId);
        
        String startStr = (String) preferences.get(QUIET_HOURS_START);
        String endStr = (String) preferences.get(QUIET_HOURS_END);
        
        if (startStr == null || endStr == null) {
            return false;
        }

        try {
            LocalTime start = LocalTime.parse(startStr);
            LocalTime end = LocalTime.parse(endStr);
            LocalTime now = LocalTime.now();

            if (start.isBefore(end)) {
                // Normal case: e.g., 22:00 to 07:00 doesn't cross midnight
                return now.isAfter(start) && now.isBefore(end);
            } else {
                // Crosses midnight: e.g., 22:00 to 07:00
                return now.isAfter(start) || now.isBefore(end);
            }
        } catch (Exception e) {
            log.warn("Failed to parse quiet hours for user {}: {}", userId, e.getMessage());
            return false;
        }
    }

    /**
     * Set quiet hours for a user.
     * 
     * @param userId User ID
     * @param start Start time (HH:mm format)
     * @param end End time (HH:mm format)
     */
    public void setQuietHours(String userId, String start, String end) {
        RMap<String, Object> preferences = getPreferencesMap(userId);
        preferences.put(QUIET_HOURS_START, start);
        preferences.put(QUIET_HOURS_END, end);
        
        log.info("Quiet hours set for user {}: {} to {}", userId, start, end);
    }

    /**
     * Clear quiet hours for a user.
     * 
     * @param userId User ID
     */
    public void clearQuietHours(String userId) {
        RMap<String, Object> preferences = getPreferencesMap(userId);
        preferences.remove(QUIET_HOURS_START);
        preferences.remove(QUIET_HOURS_END);
        
        log.info("Quiet hours cleared for user {}", userId);
    }

    /**
     * Get all preferences for a user.
     * 
     * @param userId User ID
     * @return Map of preferences
     */
    public Map<String, Object> getPreferences(String userId) {
        RMap<String, Object> preferences = getPreferencesMap(userId);
        return new HashMap<>(preferences.readAllMap());
    }

    /**
     * Get Redis map for user preferences.
     */
    private RMap<String, Object> getPreferencesMap(String userId) {
        String key = String.format(PREFERENCES_KEY, userId);
        return redissonClient.getMap(key);
    }
}

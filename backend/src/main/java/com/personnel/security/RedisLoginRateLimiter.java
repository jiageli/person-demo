package com.personnel.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

@Component
@ConditionalOnProperty(prefix = "security", name = "rate-limit-store", havingValue = "redis")
public class RedisLoginRateLimiter implements LoginRateLimiter {

    private static final String PREFIX = "login:fail:";
    private static final int MAX_FAILURES = 5;
    private static final Duration LOCK_TTL = Duration.ofMinutes(15);

    private final StringRedisTemplate redisTemplate;

    public RedisLoginRateLimiter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean isBlocked(String username, String ip) {
        String value = redisTemplate.opsForValue().get(key(username, ip));
        if (value == null) {
            return false;
        }
        try {
            return Long.parseLong(value) >= MAX_FAILURES;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    @Override
    public void onFailure(String username, String ip) {
        String key = key(username, ip);
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, LOCK_TTL);
        }
        if (count != null && count >= MAX_FAILURES) {
            redisTemplate.expire(key, LOCK_TTL);
        }
    }

    @Override
    public void onSuccess(String username, String ip) {
        redisTemplate.delete(key(username, ip));
    }

    private String key(String username, String ip) {
        return PREFIX + (username == null ? "" : username.toLowerCase(Locale.ROOT)) + ":" + (ip == null ? "" : ip);
    }
}

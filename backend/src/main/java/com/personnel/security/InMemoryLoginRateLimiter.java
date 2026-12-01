package com.personnel.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 同一 username+IP 连续 5 次失败后锁定 15 分钟；第 6 次起返回 429。
 */
@Component
@ConditionalOnProperty(prefix = "security", name = "rate-limit-store", havingValue = "memory", matchIfMissing = true)
public class InMemoryLoginRateLimiter implements LoginRateLimiter {

    private static final int MAX_FAILURES = 5;
    private static final long LOCK_MILLIS = 15L * 60L * 1000L;

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    @Override
    public boolean isBlocked(String username, String ip) {
        Attempt attempt = attempts.get(key(username, ip));
        if (attempt == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (attempt.lockUntil > now) {
            return true;
        }
        if (attempt.lockUntil > 0) {
            attempts.remove(key(username, ip));
        }
        return false;
    }

    @Override
    public void onFailure(String username, String ip) {
        String key = key(username, ip);
        long now = System.currentTimeMillis();
        attempts.compute(key, (k, existing) -> {
            if (existing == null || (existing.lockUntil > 0 && existing.lockUntil <= now)) {
                existing = new Attempt();
            }
            existing.failures++;
            if (existing.failures >= MAX_FAILURES) {
                existing.lockUntil = now + LOCK_MILLIS;
            }
            return existing;
        });
        purgeExpired(now);
    }

    @Override
    public void onSuccess(String username, String ip) {
        attempts.remove(key(username, ip));
    }

    private String key(String username, String ip) {
        return (username == null ? "" : username.toLowerCase(Locale.ROOT)) + "|" + (ip == null ? "" : ip);
    }

    private void purgeExpired(long now) {
        attempts.entrySet().removeIf(e -> e.getValue().lockUntil > 0 && e.getValue().lockUntil <= now
                && e.getValue().failures < MAX_FAILURES);
    }

    private static final class Attempt {
        private int failures;
        private long lockUntil;
    }
}

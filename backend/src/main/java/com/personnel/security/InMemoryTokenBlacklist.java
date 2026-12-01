package com.personnel.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * test/local 使用的进程内黑名单，零外部依赖。
 */
@Component
@ConditionalOnProperty(prefix = "security", name = "token-store", havingValue = "memory", matchIfMissing = true)
public class InMemoryTokenBlacklist implements TokenBlacklist {

    private final Map<String, Long> entries = new ConcurrentHashMap<>();

    @Override
    public void add(String jti, Instant expiresAt) {
        if (jti == null || expiresAt == null) {
            return;
        }
        entries.put(jti, expiresAt.toEpochMilli());
        purgeExpired();
    }

    @Override
    public boolean contains(String jti) {
        if (jti == null) {
            return false;
        }
        Long expiresAt = entries.get(jti);
        if (expiresAt == null) {
            return false;
        }
        if (expiresAt <= System.currentTimeMillis()) {
            entries.remove(jti);
            return false;
        }
        return true;
    }

    private void purgeExpired() {
        long now = System.currentTimeMillis();
        entries.entrySet().removeIf(e -> e.getValue() <= now);
    }
}

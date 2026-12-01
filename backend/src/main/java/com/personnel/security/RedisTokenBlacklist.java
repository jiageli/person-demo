package com.personnel.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 生产环境使用 Redis 保存 jti 黑名单；Redis 不可用时降级到本进程内存，保证登出仍能立即失效。
 * 异常只记录一次告警，恢复后自动重新使用 Redis。多实例部署时，Redis 故障期间的内存黑名单
 * 只能保证本实例登出的 token 失效，恢复后以 Redis 为准。
 */
@Component
@ConditionalOnProperty(prefix = "security", name = "token-store", havingValue = "redis")
public class RedisTokenBlacklist implements TokenBlacklist {

    private static final String PREFIX = "jwt:blacklist:";
    private static final Logger log = LoggerFactory.getLogger(RedisTokenBlacklist.class);

    private final StringRedisTemplate redisTemplate;
    private final Map<String, Long> fallback = new ConcurrentHashMap<>();
    private final AtomicBoolean degraded = new AtomicBoolean(false);

    public RedisTokenBlacklist(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void add(String jti, Instant expiresAt) {
        if (jti == null || expiresAt == null) {
            return;
        }
        long ttlSeconds = expiresAt.getEpochSecond() - Instant.now().getEpochSecond();
        if (ttlSeconds <= 0) {
            return;
        }
        fallback.put(jti, expiresAt.toEpochMilli());
        purgeFallback();
        try {
            redisTemplate.opsForValue().set(PREFIX + jti, "1", Duration.ofSeconds(ttlSeconds));
            recovered();
        } catch (DataAccessException ex) {
            degraded(ex);
        }
    }

    @Override
    public boolean contains(String jti) {
        if (jti == null) {
            return false;
        }
        try {
            if (Boolean.TRUE.equals(redisTemplate.hasKey(PREFIX + jti))) {
                recovered();
                return true;
            }
        } catch (DataAccessException ex) {
            degraded(ex);
        }
        // Redis 正常返回 false 时也检查本地兜底：覆盖“Redis 故障期间已登出、恢复后 key 未写入”的窗口
        return fallbackContains(jti);
    }

    private boolean fallbackContains(String jti) {
        Long expiresAt = fallback.get(jti);
        if (expiresAt == null) {
            return false;
        }
        if (expiresAt <= System.currentTimeMillis()) {
            fallback.remove(jti);
            return false;
        }
        return true;
    }

    private void purgeFallback() {
        long now = System.currentTimeMillis();
        fallback.entrySet().removeIf(entry -> entry.getValue() <= now);
    }

    private void recovered() {
        if (degraded.compareAndSet(true, false)) {
            log.info("redis token blacklist recovered");
        }
    }

    private void degraded(DataAccessException ex) {
        if (degraded.compareAndSet(false, true)) {
            log.warn("redis token blacklist unavailable, fallback to in-memory: {}", ex.getMessage());
        }
    }
}

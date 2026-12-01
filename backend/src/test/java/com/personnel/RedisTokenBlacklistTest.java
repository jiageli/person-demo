package com.personnel;

import com.personnel.security.RedisTokenBlacklist;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedisTokenBlacklistTest {

    @Test
    void fallsBackToMemoryWhenRedisIsUnavailable() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        doThrow(new RedisConnectionFailureException("redis down"))
                .when(values).set(anyString(), anyString(), any(Duration.class));
        when(redis.hasKey(anyString())).thenThrow(new RedisConnectionFailureException("redis down"));

        RedisTokenBlacklist blacklist = new RedisTokenBlacklist(redis);
        Instant expiresAt = Instant.now().plusSeconds(120);

        assertThatCode(() -> blacklist.add("jti-fallback", expiresAt)).doesNotThrowAnyException();
        assertThat(blacklist.contains("jti-fallback")).isTrue();
        assertThat(blacklist.contains("jti-unknown")).isFalse();
    }

    @Test
    void usesRedisWhenAvailable() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(redis.hasKey("jwt:blacklist:jti-redis")).thenReturn(true);

        RedisTokenBlacklist blacklist = new RedisTokenBlacklist(redis);
        assertThat(blacklist.contains("jti-redis")).isTrue();
        assertThat(blacklist.contains("jti-none")).isFalse();
    }
}

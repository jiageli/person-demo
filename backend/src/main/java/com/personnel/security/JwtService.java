package com.personnel.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtService {

    @Value("${security.jwt.secret}")
    private String secret;

    @Value("${security.jwt.expires-in:28800}")
    private long expiresInSeconds;

    private Key signingKey;

    @PostConstruct
    public void init() {
        byte[] bytes = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("security.jwt.secret 必须至少 32 字节，且只能来自环境变量/Nacos");
        }
        this.signingKey = Keys.hmacShaKeyFor(bytes);
    }

    public JwtToken generate(Long userId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(expiresInSeconds);
        String jti = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .setId(jti)
                .setSubject(String.valueOf(userId))
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(expiresAt))
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
        return new JwtToken(token, jti, expiresAt);
    }

    public Claims parse(String token) throws JwtException {
        return Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    public long getExpiresInSeconds() {
        return expiresInSeconds;
    }

    public static final class JwtToken {
        private final String token;
        private final String jti;
        private final Instant expiresAt;

        public JwtToken(String token, String jti, Instant expiresAt) {
            this.token = token;
            this.jti = jti;
            this.expiresAt = expiresAt;
        }

        public String getToken() {
            return token;
        }

        public String getJti() {
            return jti;
        }

        public Instant getExpiresAt() {
            return expiresAt;
        }
    }
}

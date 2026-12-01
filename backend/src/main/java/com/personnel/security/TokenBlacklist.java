package com.personnel.security;

import java.time.Instant;

public interface TokenBlacklist {

    void add(String jti, Instant expiresAt);

    boolean contains(String jti);
}

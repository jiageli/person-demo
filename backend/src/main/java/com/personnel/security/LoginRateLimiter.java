package com.personnel.security;

public interface LoginRateLimiter {

    boolean isBlocked(String username, String ip);

    void onFailure(String username, String ip);

    void onSuccess(String username, String ip);
}

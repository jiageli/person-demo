package com.personnel.common;

import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;

/**
 * 客户端 IP 解析：只信任反向代理（nginx）覆盖写入的 X-Real-IP，避免客户端伪造
 * X-Forwarded-For 绕过“同一 username+IP”登录限流或污染审计 IP。
 */
public final class RequestIpUtils {

    private RequestIpUtils() {
    }

    public static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String realIp = request.getHeader("X-Real-IP");
        String candidate = StringUtils.hasText(realIp) ? realIp : request.getRemoteAddr();
        if (!StringUtils.hasText(candidate)) {
            return null;
        }
        String trimmed = candidate.trim();
        return trimmed.length() > 64 ? trimmed.substring(0, 64) : trimmed;
    }
}

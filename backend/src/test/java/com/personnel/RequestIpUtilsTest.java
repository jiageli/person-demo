package com.personnel;

import com.personnel.common.RequestIpUtils;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class RequestIpUtilsTest {

    @Test
    void ignoresClientSuppliedForwardedForButUsesProxyRealIp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.1.2.3");
        request.addHeader("X-Forwarded-For", "203.0.113.9");
        request.addHeader("X-Real-IP", "10.1.2.3");
        assertThat(RequestIpUtils.clientIp(request)).isEqualTo("10.1.2.3");
    }

    @Test
    void fallsBackToRemoteAddrWhenNoProxyHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.9");
        assertThat(RequestIpUtils.clientIp(request)).isEqualTo("127.0.0.1");
    }
}

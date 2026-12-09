package com.finpay.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class RequestUtilTest {

    @AfterEach
    void resetTrust() {
        RequestUtil.setTrustForwardedFor(false);
    }

    @Test
    void forwardedForIsIgnoredByDefaultBecauseTheClientControlsIt() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.7");
        request.addHeader("X-Forwarded-For", "6.6.6.6");

        assertThat(RequestUtil.getClientIp(request)).isEqualTo("10.0.0.7");
    }

    @Test
    void behindATrustedProxyTheLastHopIsUsedNotTheForgeableFirstOne() {
        RequestUtil.setTrustForwardedFor(true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.18.0.2");
        request.addHeader("X-Forwarded-For", "6.6.6.6, 203.0.113.9");

        assertThat(RequestUtil.getClientIp(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void trustedModeFallsBackToRemoteAddrWithoutTheHeader() {
        RequestUtil.setTrustForwardedFor(true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.18.0.2");

        assertThat(RequestUtil.getClientIp(request)).isEqualTo("172.18.0.2");
    }

    @Test
    void nullRequestYieldsUnknown() {
        assertThat(RequestUtil.getClientIp(null)).isEqualTo("unknown");
    }
}

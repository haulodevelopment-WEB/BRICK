package com.brick.security;

import com.brick.common.exception.BadRequestException;
import com.brick.provisioning.service.TurnstileVerificationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SetupRateLimitFilterTest {

    @Test
    void forgedXForwardedForDoesNotBypassRateLimit() throws Exception {
        SetupRateLimitFilter filter = new SetupRateLimitFilter(new ObjectMapper(), true, 2, 900);
        FilterChain passThrough = (req, res) -> ((MockHttpServletResponse) res).setStatus(200);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/setup/register");
            req.setRemoteAddr("198.51.100.50");
            req.addHeader("X-Forwarded-For", "203.0.113." + (i + 1));
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, passThrough);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blocked = new MockHttpServletRequest("POST", "/api/setup/register");
        blocked.setRemoteAddr("198.51.100.50");
        blocked.addHeader("X-Forwarded-For", "203.0.113.99");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blocked, blockedRes, passThrough);
        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isNotBlank();
    }

    @Test
    void expiredBucketsAreEvictedFromMap() throws Exception {
        SetupRateLimitFilter filter = new SetupRateLimitFilter(new ObjectMapper(), true, 2, 1);
        FilterChain passThrough = (req, res) -> ((MockHttpServletResponse) res).setStatus(200);

        MockHttpServletRequest req1 = new MockHttpServletRequest("POST", "/api/setup/register");
        req1.setRemoteAddr("198.51.100.60");
        filter.doFilter(req1, new MockHttpServletResponse(), passThrough);
        assertThat(filter.getTrackedBucketCount()).isEqualTo(1);

        Thread.sleep(1100L);

        MockHttpServletRequest req2 = new MockHttpServletRequest("POST", "/api/setup/register");
        req2.setRemoteAddr("198.51.100.61");
        filter.doFilter(req2, new MockHttpServletResponse(), passThrough);
        assertThat(filter.getTrackedBucketCount()).isEqualTo(1);
    }

    @Test
    void turnstileFailsClosedWhenEnabledWithMissingSecretOrUnreachableUrl() {
        TurnstileVerificationService missingSecret = new TurnstileVerificationService(
                true, "", "http://127.0.0.1:1/unreachable");
        assertThatThrownBy(() -> missingSecret.verifyIfEnabled("token", "127.0.0.1"))
                .isInstanceOf(BadRequestException.class);

        TurnstileVerificationService unreachable = new TurnstileVerificationService(
                true, "test-secret", "http://127.0.0.1:1/unreachable");
        assertThatThrownBy(() -> unreachable.verifyIfEnabled("token", "127.0.0.1"))
                .isInstanceOf(BadRequestException.class);
    }
}

package com.brick.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Per-IP in-memory rate limiter for registration and email-availability endpoints.
 * Resolves client IP from X-Forwarded-For (leftmost IP) when present behind a reverse proxy,
 * falling back to request.getRemoteAddr().
 */
public class SetupRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(SetupRateLimitFilter.class);
    private static final int MAX_TRACKED_IPS = 1024;

    private final ObjectMapper objectMapper;
    private final boolean enabled;
    private final int maxRequests;
    private final long windowMillis;
    private final int emailCheckMaxRequests;
    private final long emailCheckWindowMillis;
    private final ConcurrentHashMap<String, WindowBucket> buckets = new ConcurrentHashMap<>();

    public SetupRateLimitFilter(ObjectMapper objectMapper, boolean enabled, int maxRequests, long windowSeconds) {
        this(objectMapper, enabled, maxRequests, windowSeconds, 30, windowSeconds);
    }

    public SetupRateLimitFilter(
            ObjectMapper objectMapper,
            boolean enabled,
            int maxRequests,
            long windowSeconds,
            int emailCheckMaxRequests,
            long emailCheckWindowSeconds
    ) {
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.maxRequests = Math.max(1, maxRequests);
        this.windowMillis = Math.max(1L, windowSeconds) * 1000L;
        this.emailCheckMaxRequests = Math.max(1, emailCheckMaxRequests);
        this.emailCheckWindowMillis = Math.max(1L, emailCheckWindowSeconds) * 1000L;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        String path = request.getRequestURI();
        String method = request.getMethod();
        if ("GET".equalsIgnoreCase(method)
                && ("/api/setup/email-available".equals(path) || "/api/setup/config".equals(path))) {
            return false;
        }
        if (!"POST".equalsIgnoreCase(method)) {
            return true;
        }
        return !"/api/setup/register".equals(path)
                && !"/api/setup/register-company".equals(path)
                && !"/api/setup/organizations".equals(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long now = Instant.now().toEpochMilli();
        String path = request.getRequestURI();
        boolean isGetCheck = "/api/setup/email-available".equals(path) || "/api/setup/config".equals(path);
        int limit = isGetCheck ? emailCheckMaxRequests : maxRequests;
        long winMs = isGetCheck ? emailCheckWindowMillis : windowMillis;

        evictExpiredEntries(now);

        String ip = resolveClientIp(request);
        String key = ip + "|" + path;

        WindowBucket bucket = buckets.compute(key, (k, existing) -> {
            if (existing == null || now - existing.windowStartMs >= existing.windowMillis) {
                return new WindowBucket(now, winMs);
            }
            return existing;
        });

        int current = bucket.count.incrementAndGet();
        if (current > limit) {
            long remainingMs = Math.max(1000L, winMs - (now - bucket.windowStartMs));
            long retryAfterSeconds = (remainingMs + 999L) / 1000L;
            log.info("Rate limit exceeded for IP {} on {} {} (count={}, maxRequests={}, retryAfter={}s)",
                    ip, request.getMethod(), path, current, limit, retryAfterSeconds);
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(objectMapper.writeValueAsString(Map.of(
                    "success", false,
                    "message", "Too many requests. Please try again later."
            )));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String resolveClientIp(HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        return (ip == null || ip.isBlank()) ? "unknown" : ip;
    }

    int getTrackedBucketCount() {
        return buckets.size();
    }

    private void evictExpiredEntries(long now) {
        buckets.entrySet().removeIf(entry -> now - entry.getValue().windowStartMs >= entry.getValue().windowMillis);
        if (buckets.size() >= MAX_TRACKED_IPS) {
            buckets.clear();
        }
    }

    private static final class WindowBucket {
        final long windowStartMs;
        final long windowMillis;
        final AtomicInteger count = new AtomicInteger(0);

        WindowBucket(long windowStartMs, long windowMillis) {
            this.windowStartMs = windowStartMs;
            this.windowMillis = windowMillis;
        }
    }
}

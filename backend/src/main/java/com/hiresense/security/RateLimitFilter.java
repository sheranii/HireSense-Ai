package com.hiresense.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiresense.common.ApiResponse;
import com.hiresense.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Small fixed-window, per-IP rate limiter. Good enough for a single instance;
 * swap for Redis-backed buckets when scaling horizontally.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private static final class Window {
        final long startMs;
        final AtomicInteger count = new AtomicInteger();
        Window(long startMs) { this.startMs = startMs; }
    }

    private final AppProperties properties;
    private final ObjectMapper mapper;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(AppProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/") || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        boolean authPath = path.startsWith("/api/v1/auth/");
        int limit = authPath ? properties.rateLimit().authPerMinute() : properties.rateLimit().apiPerMinute();
        String ip = clientIp(request);
        String key = (authPath ? "auth:" : "api:") + ip;
        long now = System.currentTimeMillis();
        Window window = windows.compute(key, (k, existing) ->
                existing == null || now - existing.startMs >= 60_000 ? new Window(now) : existing);
        if (window.count.incrementAndGet() > limit) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader("Retry-After", "60");
            mapper.writeValue(response.getOutputStream(), ApiResponse.error("Too many requests. Try again shortly.",
                    Map.of("code", "RATE_LIMITED")));
            return;
        }
        if (windows.size() > 10_000) {
            windows.entrySet().removeIf(e -> now - e.getValue().startMs >= 120_000);
        }
        chain.doFilter(request, response);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}

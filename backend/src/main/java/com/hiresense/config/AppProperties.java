package com.hiresense.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Cors cors, Ai ai, Storage storage, Upload upload, RateLimit rateLimit, Seed seed) {

    public record Jwt(String secret, int accessTtlMinutes, int refreshTtlDays) {}

    public record Cors(String allowedOrigins) {}

    public record Ai(String baseUrl, int timeoutSeconds, int connectTimeoutSeconds) {}

    public record Storage(String path, String backend) {}

    public record Upload(int maxSizeMb) {}

    public record RateLimit(int authPerMinute, int apiPerMinute) {}

    public record Seed(boolean demoData) {}
}

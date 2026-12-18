package com.hiresense.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiresense.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Thin HTTP client for the Python AI microservice. Every call is bounded by a
 * timeout and returns Optional.empty() on any failure so callers can degrade
 * gracefully instead of failing the request.
 */
@Component
public class AiClient {
    private static final Logger log = LoggerFactory.getLogger(AiClient.class);

    private final RestClient client;
    private final ObjectMapper mapper;
    private final AppProperties properties;

    public AiClient(RestClient aiRestClient, ObjectMapper mapper, AppProperties properties) {
        this.client = aiRestClient;
        this.mapper = mapper;
        this.properties = properties;
    }

    public Optional<JsonNode> parseResume(String resumeText) {
        return post("/api/v1/resume/parse", Map.of("text", resumeText));
    }

    public Optional<JsonNode> analyzeResume(String resumeText, String jobDescription) {
        Map<String, Object> body = jobDescription == null
                ? Map.of("text", resumeText)
                : Map.of("text", resumeText, "job_description", jobDescription);
        return post("/api/v1/resume/analyze", body);
    }

    public Optional<JsonNode> match(Map<String, Object> payload) {
        return post("/api/v1/match", payload);
    }

    public Optional<JsonNode> skillGap(Map<String, Object> payload) {
        return post("/api/v1/skill-gap", payload);
    }

    public Optional<JsonNode> interviewQuestions(Map<String, Object> payload) {
        return post("/api/v1/interview/questions", payload);
    }

    public boolean isHealthy() {
        try {
            return client.get().uri("/health").retrieve().toBodilessEntity().getStatusCode().is2xxSuccessful();
        } catch (Exception ex) {
            return false;
        }
    }

    public long timeoutSeconds() {
        return Duration.ofSeconds(properties.ai().timeoutSeconds()).toSeconds();
    }

    private Optional<JsonNode> post(String path, Map<String, Object> body) {
        long start = System.currentTimeMillis();
        try {
            String json = client.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(mapper.writeValueAsString(body))
                    .retrieve()
                    .body(String.class);
            if (json == null) return Optional.empty();
            log.info("AI call {} completed in {} ms", path, System.currentTimeMillis() - start);
            return Optional.of(mapper.readTree(json));
        } catch (Exception ex) {
            log.warn("AI call {} failed after {} ms: {}", path, System.currentTimeMillis() - start, ex.getMessage());
            return Optional.empty();
        }
    }

    public List<String> healthHints() {
        return isHealthy() ? List.of("UP") : List.of("DOWN");
    }
}

package com.hiresense.matching;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiresense.ai.AiClient;
import com.hiresense.application.MatchResultRepository;
import com.hiresense.job.JobSkillRepository;
import com.hiresense.skill.CandidateSkillRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MatchingServiceTest {

    private MatchingService service(AiClient ai) {
        return new MatchingService(ai, new ObjectMapper(), mock(JobSkillRepository.class),
                mock(CandidateSkillRepository.class), mock(MatchResultRepository.class));
    }

    @Test
    void tfidfCosineIsOneForIdenticalTextAndZeroForDisjointText() {
        double same = MatchingService.cosine("java spring boot postgresql rest api", "java spring boot postgresql rest api");
        double disjoint = MatchingService.cosine("java spring boot postgresql", "cooking gardening painting");
        assertThat(same).isCloseTo(1.0, offset(0.0001));
        assertThat(disjoint).isZero();
    }

    @Test
    void fallbackWeightsRequiredSkillsHigherAndExplainsMissingOnes() {
        AiClient ai = mock(AiClient.class);
        when(ai.match(anyMap())).thenReturn(Optional.empty()); // AI service unavailable

        Map<String, Object> payload = Map.of(
                "resume_text", "Built REST APIs with Java and Spring Boot on PostgreSQL. Led a payments project.",
                "job_text", "Backend engineer with Java, Spring Boot, PostgreSQL and Docker. Design REST APIs.",
                "job_skills", List.of(
                        Map.of("name", "Java", "weight", 3.0, "required", true),
                        Map.of("name", "Spring Boot", "weight", 3.0, "required", true),
                        Map.of("name", "Docker", "weight", 1.0, "required", false)),
                "candidate_skills", List.of(
                        Map.of("name", "Java", "proficiency", "ADVANCED"),
                        Map.of("name", "Spring Boot", "proficiency", "INTERMEDIATE")));

        MatchingService.MatchOutcome out = service(ai).evaluate(payload);
        assertThat(out.skillScore()).isCloseTo(85.71, offset(0.1));
        assertThat(out.textScore()).isBetween(1.0, 100.0);
        assertThat(out.overall()).isBetween(0.0, 100.0);
        assertThat(out.engine()).isEqualTo("fallback-tfidf");
        assertThat(out.matchedSkills()).extracting(m -> m.get("name")).containsExactly("Java", "Spring Boot");
        assertThat(out.missingSkills()).extracting(m -> m.get("name")).containsExactly("Docker");
        assertThat(String.valueOf(out.explanation().get("needs_manual_review"))).isNotBlank();
        assertThat(String.valueOf(out.explanation().get("disclaimer"))).containsIgnoringCase("not a hiring decision");
    }

    @Test
    void aiResponseOverridesFallbackWhenAvailable() throws Exception {
        AiClient ai = mock(AiClient.class);
        String json = """
                {"overall_score": 82.5, "skill_score": 90, "text_score": 0.6,
                 "matched_skills":[{"name":"Java"}], "missing_skills":[{"name":"Docker"}],
                 "explanation":{"summary":"Strong fit"},"engine":"ai-hybrid-tfidf"}
                """;
        when(ai.match(anyMap())).thenReturn(Optional.of(new ObjectMapper().readTree(json)));
        Map<String, Object> payload = Map.of(
                "resume_text", "java", "job_text", "java", "job_skills", List.of(), "candidate_skills", List.of());
        MatchingService.MatchOutcome out = service(ai).evaluate(payload);
        assertThat(out.overall()).isEqualTo(82.5);
        assertThat(out.textScore()).isEqualTo(60.0); // normalised from 0..1 to 0..100
        assertThat(out.engine()).isEqualTo("ai-hybrid-tfidf");
        assertThat(out.explanation()).containsEntry("summary", "Strong fit");
    }

    @Test
    void maliciousAiPayloadIsIgnoredWhenParsingFails() throws Exception {
        AiClient ai = mock(AiClient.class);
        // A response with wrong types must not crash the matching flow.
        when(ai.match(anyMap())).thenReturn(Optional.of(new ObjectMapper().readTree("{\"overall_score\":\"not-a-number\"}")));
        Map<String, Object> payload = Map.of(
                "resume_text", "Java Spring Boot developer",
                "job_text", "Java Spring Boot role",
                "job_skills", List.of(Map.of("name", "Java", "weight", 2.0, "required", true)),
                "candidate_skills", List.of(Map.of("name", "Java")));
        MatchingService.MatchOutcome out = service(ai).evaluate(payload);
        assertThat(out.overall()).isBetween(0.0, 100.0);
        assertThat(out.skillScore()).isEqualTo(100.0);
    }
}

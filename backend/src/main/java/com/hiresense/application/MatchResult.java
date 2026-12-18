package com.hiresense.application;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "match_results")
public class MatchResult {
    @Id
    @GeneratedValue
    public UUID id;

    @Column(name = "application_id", nullable = false)
    public UUID applicationId;

    @Column(name = "job_id", nullable = false)
    public UUID jobId;

    @Column(name = "candidate_id", nullable = false)
    public UUID candidateId;

    @Column(name = "overall_score", nullable = false)
    public BigDecimal overallScore;

    @Column(name = "skill_score", nullable = false)
    public BigDecimal skillScore;

    @Column(name = "text_score", nullable = false)
    public BigDecimal textScore;

    @Column(name = "semantic_score")
    public BigDecimal semanticScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "matched_skills", nullable = false, columnDefinition = "jsonb")
    public List<Map<String, Object>> matchedSkills;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "missing_skills", nullable = false, columnDefinition = "jsonb")
    public List<Map<String, Object>> missingSkills;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    public Map<String, Object> explanation;

    @Column(name = "needs_review", nullable = false)
    public boolean needsReview = true;

    @Column(nullable = false, length = 30)
    public String engine = "ai-service";

    @Column(name = "created_at", nullable = false, updatable = false)
    public Instant createdAt = Instant.now();
}

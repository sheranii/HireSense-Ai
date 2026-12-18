package com.hiresense.interview;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "interview_questions")
public class InterviewQuestion {
    @Id
    @GeneratedValue
    public UUID id;

    @Column(name = "candidate_id", nullable = false)
    public UUID candidateId;

    @Column(name = "job_id")
    public UUID jobId;

    @Column(nullable = false, length = 20)
    public String category;

    @Column(nullable = false, columnDefinition = "TEXT")
    public String question;

    @Column(name = "suggested_answer", nullable = false, columnDefinition = "TEXT")
    public String suggestedAnswer;

    @Column(columnDefinition = "TEXT")
    public String explanation;

    @Column(nullable = false, length = 20)
    public String difficulty = "MEDIUM";

    @Column(name = "created_at", nullable = false, updatable = false)
    public Instant createdAt = Instant.now();
}

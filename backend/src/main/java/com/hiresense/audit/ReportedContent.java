package com.hiresense.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reported_content")
public class ReportedContent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "reporter_id", nullable = false)
    public UUID reporterId;

    @Column(name = "job_id")
    public UUID jobId;

    @Column(name = "application_id")
    public UUID applicationId;

    @Column(nullable = false, length = 80)
    public String reason;

    @Column(columnDefinition = "TEXT")
    public String details;

    @Column(nullable = false, length = 20)
    public String status = "OPEN";

    @Column(name = "created_at", nullable = false, updatable = false)
    public Instant createdAt = Instant.now();
}

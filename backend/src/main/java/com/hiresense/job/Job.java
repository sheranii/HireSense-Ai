package com.hiresense.job;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "jobs")
public class Job {
    @Id
    @GeneratedValue
    public UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "recruiter_id")
    public com.hiresense.user.User recruiter;

    @Column(nullable = false, length = 160)
    public String title;

    @Column(nullable = false, length = 160)
    public String company;

    @Column(nullable = false, columnDefinition = "TEXT")
    public String description;

    @Column(columnDefinition = "TEXT")
    public String responsibilities;

    public String location;

    @Column(nullable = false)
    public boolean remote = false;

    @Column(name = "employment_type", nullable = false, length = 30)
    public String employmentType = "FULL_TIME";

    @Column(name = "experience_level", nullable = false, length = 30)
    public String experienceLevel = "MID";

    @Column(name = "min_salary")
    public Integer minSalary;

    @Column(name = "max_salary")
    public Integer maxSalary;

    @Column(nullable = false, length = 3)
    public String currency = "USD";

    @Column(nullable = false, length = 20)
    public String status = "DRAFT";

    @Column(name = "published_at")
    public Instant publishedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}

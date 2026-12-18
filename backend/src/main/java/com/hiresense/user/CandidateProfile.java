package com.hiresense.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "candidate_profiles")
public class CandidateProfile {
    @Id
    public UUID userId;

    @MapsId
    @OneToOne
    @JoinColumn(name = "user_id")
    public User user;

    public String headline;
    public String location;
    @Column(columnDefinition = "TEXT")
    public String bio;

    @Column(name = "years_experience")
    public BigDecimal yearsExperience;

    public String phone;

    @Column(name = "linkedin_url")
    public String linkedinUrl;

    @Column(name = "github_url")
    public String githubUrl;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt = Instant.now();
}

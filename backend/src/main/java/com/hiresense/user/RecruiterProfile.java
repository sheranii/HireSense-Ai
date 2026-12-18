package com.hiresense.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "recruiter_profiles")
public class RecruiterProfile {
    @Id
    public UUID userId;

    @MapsId
    @OneToOne
    @JoinColumn(name = "user_id")
    public User user;

    @Column(name = "company_name")
    public String companyName;

    @Column(name = "job_title")
    public String jobTitle;

    @Column(name = "company_website")
    public String companyWebsite;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt = Instant.now();
}

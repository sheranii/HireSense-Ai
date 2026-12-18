package com.hiresense.interview;

import com.hiresense.application.Application;
import com.hiresense.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "interviews")
public class Interview {
    @Id
    @GeneratedValue
    public UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "application_id")
    public Application application;

    @ManyToOne(optional = false)
    @JoinColumn(name = "scheduled_by")
    public User scheduledBy;

    @Column(name = "scheduled_at", nullable = false)
    public Instant scheduledAt;

    @Column(name = "duration_minutes", nullable = false)
    public int durationMinutes = 45;

    @Column(nullable = false, length = 20)
    public String mode = "VIDEO";

    @Column(name = "location_or_link", length = 500)
    public String locationOrLink;

    @Column(columnDefinition = "TEXT")
    public String notes;

    @Column(nullable = false, length = 20)
    public String status = "SCHEDULED";

    @Column(name = "created_at", nullable = false, updatable = false)
    public Instant createdAt = Instant.now();
}

package com.hiresense.job;

import com.hiresense.skill.Skill;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "job_skills")
public class JobSkill {
    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "job_id")
        public UUID jobId;

        @Column(name = "skill_id")
        public Long skillId;

        public Id() {}

        public Id(UUID jobId, Long skillId) {
            this.jobId = jobId;
            this.skillId = skillId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Id other && Objects.equals(jobId, other.jobId) && Objects.equals(skillId, other.skillId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(jobId, skillId);
        }
    }

    @EmbeddedId
    public Id id = new Id();

    @MapsId("jobId")
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "job_id")
    public Job job;

    @MapsId("skillId")
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "skill_id")
    public Skill skill;

    @Column(nullable = false)
    public BigDecimal weight = BigDecimal.ONE;

    @Column(nullable = false)
    public boolean required = true;
}

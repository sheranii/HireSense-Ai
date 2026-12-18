package com.hiresense.skill;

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
@Table(name = "candidate_skills")
public class CandidateSkill {
    @Embeddable
    public static class Id implements Serializable {
        @Column(name = "candidate_id")
        public UUID candidateId;

        @Column(name = "skill_id")
        public Long skillId;

        public Id() {}

        public Id(UUID candidateId, Long skillId) {
            this.candidateId = candidateId;
            this.skillId = skillId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Id other && Objects.equals(candidateId, other.candidateId)
                    && Objects.equals(skillId, other.skillId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(candidateId, skillId);
        }
    }

    @EmbeddedId
    public Id id = new Id();

    @MapsId("candidateId")
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "candidate_id")
    public com.hiresense.user.User candidate;

    @MapsId("skillId")
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "skill_id")
    public Skill skill;

    @Column(nullable = false, length = 20)
    public String proficiency = "INTERMEDIATE";

    @Column(name = "years_experience")
    public BigDecimal yearsExperience;

    @Column(nullable = false, length = 20)
    public String source = "MANUAL";
}

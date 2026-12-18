package com.hiresense.application;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MatchResultRepository extends JpaRepository<MatchResult, UUID> {
    Optional<MatchResult> findFirstByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    List<MatchResult> findByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    List<MatchResult> findByCandidateIdOrderByCreatedAtDesc(UUID candidateId);

    @Modifying
    @Query("delete from MatchResult m where m.applicationId = :applicationId")
    int deleteByApplicationId(@Param("applicationId") UUID applicationId);
}

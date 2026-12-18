package com.hiresense.resume;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ResumeAnalysisRepository extends JpaRepository<ResumeAnalysis, UUID> {
    List<ResumeAnalysis> findByResumeIdOrderByCreatedAtDesc(UUID resumeId);

    Optional<ResumeAnalysis> findFirstByResumeIdOrderByCreatedAtDesc(UUID resumeId);

    Optional<ResumeAnalysis> findFirstByResumeIdAndJobIdOrderByCreatedAtDesc(UUID resumeId, UUID jobId);

    @Modifying
    @Query("delete from ResumeAnalysis a where a.resume.id = :resumeId")
    int deleteByResumeId(@Param("resumeId") UUID resumeId);
}

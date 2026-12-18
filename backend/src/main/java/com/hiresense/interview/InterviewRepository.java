package com.hiresense.interview;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface InterviewRepository extends JpaRepository<Interview, UUID> {
    List<Interview> findByApplicationIdOrderByScheduledAtDesc(UUID applicationId);

    @Modifying
    @Query("delete from Interview i where i.application.id = :applicationId")
    int deleteByApplicationId(@Param("applicationId") UUID applicationId);

    @Query("select i from Interview i join fetch i.application a join fetch a.job j join fetch a.candidate c where j.recruiter.id = :rid order by i.scheduledAt asc")
    List<Interview> findByRecruiter(@Param("rid") UUID recruiterId);

    @Query("select i from Interview i join fetch i.application a join fetch a.job j join fetch a.candidate c where a.candidate.id = :cid order by i.scheduledAt asc")
    List<Interview> findByCandidate(@Param("cid") UUID candidateId);
}

package com.hiresense.application;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationRepository extends JpaRepository<Application, UUID> {

    @Query("""
            select a from Application a
            where a.job.id = :jobId
              and (:status is null or a.status = :status)
              and (cast(:query as string) is null or lower(a.candidate.fullName) like lower(concat('%', cast(:query as string), '%'))
                   or lower(a.candidate.email) like lower(concat('%', cast(:query as string), '%')))
              and (cast(:skill as string) is null or exists (
                   select 1 from CandidateSkill cs
                   where cs.candidate.id = a.candidate.id and lower(cs.skill.name) = lower(cast(:skill as string))))
            """)
    Page<Application> findForJob(@Param("jobId") UUID jobId,
                                 @Param("status") ApplicationStatus status,
                                 @Param("query") String query,
                                 @Param("skill") String skill,
                                 Pageable pageable);

    Page<Application> findByCandidateId(UUID candidateId, Pageable pageable);

    List<Application> findByCandidateIdOrderByCreatedAtDesc(UUID candidateId);

    List<Application> findByJobIdOrderByCreatedAtDesc(UUID jobId);

    Optional<Application> findByJobIdAndCandidateId(UUID jobId, UUID candidateId);

    boolean existsByJobIdAndCandidateId(UUID jobId, UUID candidateId);

    long countByJobId(UUID jobId);

    long countByJobIdAndStatus(UUID jobId, ApplicationStatus status);

    long countByCandidateId(UUID candidateId);

    long countByStatus(ApplicationStatus status);

    @Query("select a.status, count(a) from Application a where a.job.recruiter.id = :recruiterId group by a.status")
    List<Object[]> statusFunnelForRecruiter(@Param("recruiterId") UUID recruiterId);

    @Query("select a.status, count(a) from Application a where a.candidate.id = :candidateId group by a.status")
    List<Object[]> statusDistributionForCandidate(@Param("candidateId") UUID candidateId);

    @Query("select a from Application a join fetch a.job j join fetch a.candidate where j.recruiter.id = :recruiterId and a.createdAt >= :after")
    List<Application> findRecentForRecruiter(@Param("recruiterId") UUID recruiterId, @Param("after") java.time.Instant after);

    @Query("select a from Application a where a.candidate.id = :candidateId and a.createdAt >= :after")
    List<Application> findRecentForCandidate(@Param("candidateId") UUID candidateId, @Param("after") java.time.Instant after);

    @Query("select count(a) from Application a join a.job j where j.recruiter.id = :recruiterId")
    long countForRecruiter(@Param("recruiterId") UUID recruiterId);

    @Query("select a from Application a join fetch a.job j join fetch a.candidate c left join fetch a.resume where a.id = :id")
    Optional<Application> findDetailedById(@Param("id") UUID id);

    @Query("select a from Application a join fetch a.job j join fetch a.candidate c where j.recruiter.id = :recruiterId order by a.createdAt desc")
    List<Application> findRecentByRecruiter(@Param("recruiterId") UUID recruiterId, Pageable pageable);

    List<Application> findByResumeId(UUID resumeId);

    @Modifying
    @Query("delete from Application a where a.resume.id = :resumeId")
    int deleteByResumeId(@Param("resumeId") UUID resumeId);
}

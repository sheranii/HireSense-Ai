package com.hiresense.job;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface JobRepository extends JpaRepository<Job, UUID> {

    @Query("""
            select j from Job j
            where j.status = 'PUBLISHED'
              and (:query is null or lower(j.title) like lower(concat('%', :query, '%'))
                   or lower(j.company) like lower(concat('%', :query, '%'))
                   or lower(coalesce(j.description, '')) like lower(concat('%', :query, '%')))
              and (:location is null or lower(coalesce(j.location, '')) like lower(concat('%', :location, '%')))
              and (:remote is null or j.remote = :remote)
              and (:level is null or j.experienceLevel = :level)
              and (:type is null or j.employmentType = :type)
            """)
    Page<Job> searchPublished(@Param("query") String query,
                              @Param("location") String location,
                              @Param("remote") Boolean remote,
                              @Param("level") String level,
                              @Param("type") String type,
                              Pageable pageable);

    Page<Job> findByRecruiterId(UUID recruiterId, Pageable pageable);

    long countByRecruiterIdAndStatus(UUID recruiterId, String status);

    long countByRecruiterId(UUID recruiterId);

    List<Job> findByRecruiterIdAndStatusOrderByPublishedAtDesc(UUID recruiterId, String status);

    long countByStatus(String status);

    List<Job> findByStatusOrderByPublishedAtDesc(String status);
}

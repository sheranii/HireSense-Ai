package com.hiresense.job;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface JobSkillRepository extends JpaRepository<JobSkill, JobSkill.Id> {

    @Query("select js from JobSkill js join fetch js.skill where js.job.id = :jobId order by js.required desc, js.weight desc")
    List<JobSkill> findByJobId(@Param("jobId") UUID jobId);

    @Modifying
    @Query("delete from JobSkill js where js.job.id = :jobId")
    void deleteByJobId(@Param("jobId") UUID jobId);

    @Query("""
            select js.skill.name, count(distinct js.job.id) from JobSkill js
            where js.job.recruiter.id = :recruiterId
            group by js.skill.name order by count(distinct js.job.id) desc
            """)
    List<Object[]> skillDistribution(@Param("recruiterId") UUID recruiterId);
}

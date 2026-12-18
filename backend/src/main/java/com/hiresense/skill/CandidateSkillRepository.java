package com.hiresense.skill;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CandidateSkillRepository extends JpaRepository<CandidateSkill, CandidateSkill.Id> {

    @Query("select cs from CandidateSkill cs join fetch cs.skill where cs.candidate.id = :candidateId")
    List<CandidateSkill> findByCandidateId(@Param("candidateId") UUID candidateId);

    @Modifying
    @Query("delete from CandidateSkill cs where cs.candidate.id = :candidateId and cs.source = :source")
    void deleteByCandidateIdAndSource(@Param("candidateId") UUID candidateId, @Param("source") String source);
}

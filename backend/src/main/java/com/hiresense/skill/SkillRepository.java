package com.hiresense.skill;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SkillRepository extends JpaRepository<Skill, Long> {
    Optional<Skill> findByNameIgnoreCase(String name);

    List<Skill> findByNameIn(Collection<String> names);

    List<Skill> findAllByOrderByNameAsc();
}

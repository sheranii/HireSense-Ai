package com.hiresense.skill;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "skills")
public class Skill {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, unique = true, length = 80)
    public String name;

    @Column(nullable = false, length = 60)
    public String category;

    /** Pipe-separated lowercase aliases, e.g. "postgres|postgresql". */
    public String aliases = "";

    protected Skill() {}

    public Skill(String name, String category, String aliases) {
        this.name = name;
        this.category = category;
        this.aliases = aliases == null ? "" : aliases;
    }
}

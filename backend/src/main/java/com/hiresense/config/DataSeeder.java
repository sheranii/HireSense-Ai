package com.hiresense.config;

import com.hiresense.job.Job;
import com.hiresense.job.JobRepository;
import com.hiresense.job.JobSkill;
import com.hiresense.job.JobSkillRepository;
import com.hiresense.skill.Skill;
import com.hiresense.skill.SkillRepository;
import com.hiresense.user.CandidateProfile;
import com.hiresense.user.RecruiterProfile;
import com.hiresense.user.Role;
import com.hiresense.user.RoleRepository;
import com.hiresense.user.User;
import com.hiresense.user.UserRepository;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Ensures reference data exists (in tests and fresh databases), and optionally
 * creates demo accounts and jobs when app.seed.demo-data=true.
 */
@Component
public class DataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    private static final String[][] BASE_SKILLS = {
            {"Java", "Backend", "java 17|java 21|core java"},
            {"Spring Boot", "Backend", "spring|springboot"},
            {"Python", "Backend", "python3"},
            {"FastAPI", "Backend", "fast api"},
            {"SQL", "Database", "postgresql|mysql|sql queries"},
            {"PostgreSQL", "Database", "postgres"},
            {"React", "Frontend", "reactjs|react.js"},
            {"TypeScript", "Frontend", "ts"},
            {"JavaScript", "Frontend", "js|es6"},
            {"Tailwind CSS", "Frontend", "tailwind"},
            {"Docker", "DevOps", "containers"},
            {"AWS", "Cloud", "amazon web services"},
            {"Machine Learning", "AI/ML", "ml"},
            {"REST APIs", "Backend", "rest|api design"},
            {"System Design", "Architecture", "distributed systems"},
            {"Data Structures", "CS Fundamentals", "dsa|algorithms"},
            {"Communication", "Soft Skills", "collaboration"},
            {"Problem Solving", "Soft Skills", "analytical thinking"},
    };

    private final RoleRepository roleRepo;
    private final SkillRepository skillRepo;
    private final UserRepository userRepo;
    private final JobRepository jobRepo;
    private final JobSkillRepository jobSkillRepo;
    private final PasswordEncoder encoder;
    private final AppProperties properties;
    private final EntityManager entityManager;

    public DataSeeder(RoleRepository roleRepo, SkillRepository skillRepo, UserRepository userRepo,
                      JobRepository jobRepo, JobSkillRepository jobSkillRepo, PasswordEncoder encoder,
                      AppProperties properties, EntityManager entityManager) {
        this.roleRepo = roleRepo;
        this.skillRepo = skillRepo;
        this.userRepo = userRepo;
        this.jobRepo = jobRepo;
        this.jobSkillRepo = jobSkillRepo;
        this.encoder = encoder;
        this.properties = properties;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (String name : List.of("CANDIDATE", "RECRUITER", "ADMIN")) {
            roleRepo.findByName(name).orElseGet(() -> roleRepo.save(new Role(name)));
        }
        if (skillRepo.count() == 0) {
            for (String[] s : BASE_SKILLS) {
                skillRepo.save(new Skill(s[0], s[1], s[2]));
            }
        }
        if (properties.seed().demoData() && !userRepo.existsByEmailIgnoreCase("recruiter@hiresense.dev")) {
            seedDemo();
        }
    }

    private void seedDemo() {
        User recruiter = createUser("recruiter@hiresense.dev", "Demo Recruiter", "Password123", "RECRUITER");
        RecruiterProfile rp = new RecruiterProfile();
        rp.user = recruiter;
        rp.companyName = "Northwind Labs";
        rp.jobTitle = "Technical Recruiter";
        entityManager.persist(rp);

        createUser("candidate@hiresense.dev", "Demo Candidate", "Password123", "CANDIDATE");
        createUser("admin@hiresense.dev", "Demo Admin", "Password123", "ADMIN");

        Job job = new Job();
        job.recruiter = recruiter;
        job.title = "Backend Engineer (Java)";
        job.company = "Northwind Labs";
        job.location = "Berlin, Germany";
        job.remote = true;
        job.experienceLevel = "MID";
        job.status = "PUBLISHED";
        job.publishedAt = Instant.now();
        job.description = "We are looking for a backend engineer to design and build REST APIs with Java 21 and "
                + "Spring Boot. You will model relational data in PostgreSQL, write automated tests, and ship "
                + "services with Docker. Experience with system design and clean architecture is valued.";
        job.responsibilities = "Design APIs, review code, own services in production, collaborate with product teams.";
        jobRepo.save(job);
        linkSkill(job, "Java", "3.00", true);
        linkSkill(job, "Spring Boot", "3.00", true);
        linkSkill(job, "PostgreSQL", "2.00", true);
        linkSkill(job, "Docker", "1.00", false);
        linkSkill(job, "REST APIs", "2.00", true);

        Job dataJob = new Job();
        dataJob.recruiter = recruiter;
        dataJob.title = "Junior ML Engineer";
        dataJob.company = "Northwind Labs";
        dataJob.location = "Remote";
        dataJob.remote = true;
        dataJob.experienceLevel = "JUNIOR";
        dataJob.status = "PUBLISHED";
        dataJob.publishedAt = Instant.now();
        dataJob.description = "Join the applied AI team to build Python data pipelines and machine learning models "
                + "with scikit-learn. You will evaluate models, write tests, and deploy FastAPI services.";
        jobRepo.save(dataJob);
        linkSkill(dataJob, "Python", "3.00", true);
        linkSkill(dataJob, "Machine Learning", "3.00", true);
        linkSkill(dataJob, "FastAPI", "1.00", false);
        linkSkill(dataJob, "SQL", "2.00", true);
        log.info("Seeded demo accounts (password: Password123) and 2 published jobs");
    }

    private User createUser(String email, String name, String password, String roleName) {
        User user = new User();
        user.email = email;
        user.fullName = name;
        user.passwordHash = encoder.encode(password);
        user.roles.add(roleRepo.findByName(roleName).orElseThrow());
        userRepo.save(user);
        if ("CANDIDATE".equals(roleName)) {
            CandidateProfile cp = new CandidateProfile();
            cp.user = user;
            cp.headline = "Software Engineer";
            cp.location = "Berlin, Germany";
            entityManager.persist(cp);
        }
        return user;
    }

    private void linkSkill(Job job, String skillName, String weight, boolean required) {
        Skill skill = skillRepo.findByNameIgnoreCase(skillName).orElseThrow();
        JobSkill js = new JobSkill();
        js.job = job;
        js.skill = skill;
        js.id = new JobSkill.Id(job.id, skill.id);
        js.weight = new BigDecimal(weight);
        js.required = required;
        jobSkillRepo.save(js);
    }
}

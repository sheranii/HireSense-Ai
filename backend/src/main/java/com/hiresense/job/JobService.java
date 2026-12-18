package com.hiresense.job;

import com.hiresense.application.ApplicationRepository;
import com.hiresense.audit.AuditService;
import com.hiresense.common.ApiException;
import com.hiresense.common.PageResponse;
import com.hiresense.skill.Skill;
import com.hiresense.skill.SkillRepository;
import com.hiresense.user.User;
import com.hiresense.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class JobService {
    private final JobRepository jobs;
    private final JobSkillRepository jobSkills;
    private final SkillRepository skills;
    private final UserRepository users;
    private final AuditService audit;
    private final ApplicationRepository applications;

    public JobService(JobRepository jobs, JobSkillRepository jobSkills, SkillRepository skills,
                      UserRepository users, AuditService audit, ApplicationRepository applications) {
        this.jobs = jobs;
        this.jobSkills = jobSkills;
        this.skills = skills;
        this.users = users;
        this.audit = audit;
        this.applications = applications;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> searchPublished(String q, String location, Boolean remote, String level,
                                                              String type, String sort, int page, int size) {
        Sort order = switch (sort == null ? "newest" : sort) {
            case "salary" -> Sort.by(Sort.Order.desc("maxSalary").nullsLast());
            case "title" -> Sort.by(Sort.Order.asc("title"));
            default -> Sort.by(Sort.Order.desc("publishedAt"));
        };
        Pageable pageable = PageRequest.of(Math.max(0, page), clamp(size, 1, 50), order);
        Page<Job> result = jobs.searchPublished(blankToNull(q), blankToNull(location), remote,
                blankToNull(level), blankToNull(type), pageable);
        return PageResponse.from(result, j -> summary(j, false));
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> listMine(UUID recruiterId, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), clamp(size, 1, 50), Sort.by(Sort.Order.desc("updatedAt")));
        return PageResponse.from(jobs.findByRecruiterId(recruiterId, pageable), j -> summary(j, true));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getVisible(UUID id, UUID viewerId, boolean staff) {
        Job job = jobs.findById(id).orElseThrow(() -> ApiException.notFound("Job not found"));
        boolean owner = job.recruiter != null && job.recruiter.id.equals(viewerId);
        if (!"PUBLISHED".equals(job.status) && !owner && !staff) {
            throw ApiException.notFound("Job not found");
        }
        return detail(job);
    }

    @Transactional
    public Map<String, Object> create(UUID recruiterId, JobDtos.JobRequest req) {
        validateSalary(req);
        User recruiter = users.findById(recruiterId).orElseThrow(() -> ApiException.notFound("Recruiter not found"));
        Job job = new Job();
        job.recruiter = recruiter;
        apply(job, req);
        job.status = "DRAFT";
        jobs.save(job);
        syncSkills(job, req.skills());
        audit.record(recruiterId, "JOB_CREATED", "JOB", job.id.toString(), Map.of("title", job.title));
        return detail(job);
    }

    @Transactional
    public Map<String, Object> update(UUID recruiterId, UUID jobId, JobDtos.JobRequest req) {
        validateSalary(req);
        Job job = ownedJob(recruiterId, jobId);
        apply(job, req);
        jobs.save(job);
        syncSkills(job, req.skills());
        audit.record(recruiterId, "JOB_UPDATED", "JOB", jobId.toString(), Map.of("title", job.title));
        return detail(job);
    }

    @Transactional
    public Map<String, Object> changeStatus(UUID recruiterId, UUID jobId, String status) {
        Job job = ownedJob(recruiterId, jobId);
        if ("PUBLISHED".equals(status)) {
            if (jobSkills.findByJobId(jobId).isEmpty()) {
                throw ApiException.badRequest("Add at least one required skill before publishing");
            }
            if (job.description == null || job.description.trim().length() < 40) {
                throw ApiException.badRequest("Job description is too short to publish");
            }
            job.status = "PUBLISHED";
            if (job.publishedAt == null) job.publishedAt = Instant.now();
        } else if ("CLOSED".equals(status)) {
            job.status = "CLOSED";
        } else if ("DRAFT".equals(status)) {
            job.status = "DRAFT";
        } else {
            throw ApiException.badRequest("Unsupported job status");
        }
        jobs.save(job);
        audit.record(recruiterId, "JOB_" + status, "JOB", jobId.toString(), Map.of("title", job.title));
        return detail(job);
    }

    @Transactional
    public void deleteDraft(UUID recruiterId, UUID jobId) {
        Job job = ownedJob(recruiterId, jobId);
        if (!"DRAFT".equals(job.status)) {
            throw ApiException.badRequest("Only draft jobs can be deleted. Close a published job instead.");
        }
        jobs.delete(job);
        audit.record(recruiterId, "JOB_DELETED", "JOB", jobId.toString(), Map.of("title", job.title));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> skillTaxonomy() {
        return skills.findAllByOrderByNameAsc().stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("id", s.id);
            m.put("name", s.name);
            m.put("category", s.category);
            return m;
        }).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(Job job) {
        Map<String, Object> m = summary(job, true);
        m.put("description", job.description);
        m.put("responsibilities", job.responsibilities);
        m.put("minSalary", job.minSalary);
        m.put("maxSalary", job.maxSalary);
        m.put("currency", job.currency);
        m.put("status", job.status);
        m.put("skills", jobSkills.findByJobId(job.id).stream().map(js -> {
            Map<String, Object> s = new LinkedHashMap<String, Object>();
            s.put("id", js.skill.id);
            s.put("name", js.skill.name);
            s.put("category", js.skill.category);
            s.put("weight", js.weight);
            s.put("required", js.required);
            return s;
        }).toList());
        m.put("recruiterId", job.recruiter != null ? job.recruiter.id : null);
        return m;
    }

    private Map<String, Object> summary(Job job, boolean forOwner) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", job.id);
        m.put("title", job.title);
        m.put("company", job.company);
        m.put("location", job.location);
        m.put("remote", job.remote);
        m.put("employmentType", job.employmentType);
        m.put("experienceLevel", job.experienceLevel);
        m.put("status", job.status);
        m.put("publishedAt", job.publishedAt);
        m.put("createdAt", job.createdAt);
        m.put("updatedAt", job.updatedAt);
        if (forOwner) {
            m.put("applicationCount", applications.countByJobId(job.id));
        }
        m.put("skills", jobSkills.findByJobId(job.id).stream().map(js -> js.skill.name).toList());
        return m;
    }

    private void apply(Job job, JobDtos.JobRequest req) {
        job.title = req.title().trim();
        job.company = req.company().trim();
        job.description = req.description().trim();
        job.responsibilities = blankToNull(req.responsibilities());
        job.location = blankToNull(req.location());
        job.remote = Boolean.TRUE.equals(req.remote());
        job.employmentType = req.employmentType() == null ? "FULL_TIME" : req.employmentType();
        job.experienceLevel = req.experienceLevel() == null ? "MID" : req.experienceLevel();
        job.minSalary = req.minSalary();
        job.maxSalary = req.maxSalary();
        job.currency = req.currency() == null ? "USD" : req.currency().toUpperCase();
    }

    private void syncSkills(Job job, List<JobDtos.SkillInput> inputs) {
        jobSkills.deleteByJobId(job.id);
        jobSkills.flush();
        Map<String, JobDtos.SkillInput> unique = new LinkedHashMap<>();
        for (JobDtos.SkillInput input : inputs) {
            unique.putIfAbsent(input.name().trim().toLowerCase(), input);
        }
        for (JobDtos.SkillInput input : unique.values()) {
            String name = input.name().trim();
            Skill skill = skills.findByNameIgnoreCase(name).orElseGet(() -> {
                String formatted = name.length() > 80 ? name.substring(0, 80) : name;
                return skills.save(new Skill(formatted, "Custom", ""));
            });
            JobSkill js = new JobSkill();
            js.id = new JobSkill.Id(job.id, skill.id);
            js.job = job;
            js.skill = skill;
            js.weight = input.weight() == null ? BigDecimal.ONE : input.weight();
            js.required = input.required() == null || input.required();
            jobSkills.save(js);
        }
    }

    private Job ownedJob(UUID recruiterId, UUID jobId) {
        Job job = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("Job not found"));
        if (job.recruiter == null || !job.recruiter.id.equals(recruiterId)) {
            throw ApiException.forbidden("You can only manage jobs that you created");
        }
        return job;
    }

    private void validateSalary(JobDtos.JobRequest req) {
        if (req.minSalary() != null && req.maxSalary() != null && req.maxSalary() < req.minSalary()) {
            throw ApiException.badRequest("Maximum salary must be greater than or equal to minimum salary");
        }
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}

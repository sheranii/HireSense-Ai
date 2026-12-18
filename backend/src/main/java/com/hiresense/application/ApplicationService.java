package com.hiresense.application;

import com.hiresense.audit.AuditService;
import com.hiresense.common.ApiException;
import com.hiresense.common.PageResponse;
import com.hiresense.job.Job;
import com.hiresense.job.JobRepository;
import com.hiresense.job.JobService;
import com.hiresense.matching.MatchingService;
import com.hiresense.notification.NotificationService;
import com.hiresense.resume.Resume;
import com.hiresense.resume.ResumeRepository;
import com.hiresense.user.User;
import com.hiresense.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ApplicationService {
    /** Allowed stage transitions. Final decisions stay with the recruiter. */
    private static final Map<ApplicationStatus, Set<ApplicationStatus>> TRANSITIONS = Map.of(
            ApplicationStatus.APPLIED, EnumSet.of(ApplicationStatus.UNDER_REVIEW, ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN),
            ApplicationStatus.UNDER_REVIEW, EnumSet.of(ApplicationStatus.SHORTLISTED, ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN),
            ApplicationStatus.SHORTLISTED, EnumSet.of(ApplicationStatus.INTERVIEW_SCHEDULED, ApplicationStatus.REJECTED),
            ApplicationStatus.INTERVIEW_SCHEDULED, EnumSet.of(ApplicationStatus.INTERVIEW_COMPLETED, ApplicationStatus.SHORTLISTED, ApplicationStatus.REJECTED),
            ApplicationStatus.INTERVIEW_COMPLETED, EnumSet.of(ApplicationStatus.OFFERED, ApplicationStatus.REJECTED),
            ApplicationStatus.OFFERED, EnumSet.noneOf(ApplicationStatus.class),
            ApplicationStatus.REJECTED, EnumSet.noneOf(ApplicationStatus.class),
            ApplicationStatus.WITHDRAWN, EnumSet.noneOf(ApplicationStatus.class)
    );

    private final ApplicationRepository applications;
    private final ApplicationStatusHistoryRepository history;
    private final JobRepository jobs;
    private final JobService jobService;
    private final ResumeRepository resumes;
    private final UserRepository users;
    private final MatchingService matching;
    private final NotificationService notifications;
    private final AuditService audit;
    private final MatchResultRepository matchResults;

    public ApplicationService(ApplicationRepository applications, ApplicationStatusHistoryRepository history,
                              JobRepository jobs, JobService jobService, ResumeRepository resumes,
                              UserRepository users, MatchingService matching, NotificationService notifications,
                              AuditService audit, MatchResultRepository matchResults) {
        this.applications = applications;
        this.history = history;
        this.jobs = jobs;
        this.jobService = jobService;
        this.resumes = resumes;
        this.users = users;
        this.matching = matching;
        this.notifications = notifications;
        this.audit = audit;
        this.matchResults = matchResults;
    }

    @Transactional
    public Map<String, Object> apply(UUID candidateId, UUID jobId, UUID resumeId, String coverLetter) {
        Job job = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("Job not found"));
        if (!"PUBLISHED".equals(job.status)) {
            throw ApiException.badRequest("This job is not accepting applications");
        }
        Resume resume = resumes.findByIdAndCandidateId(resumeId, candidateId)
                .orElseThrow(() -> ApiException.notFound("Resume not found. Upload a resume before applying."));
        if (applications.existsByJobIdAndCandidateId(jobId, candidateId)) {
            throw ApiException.conflict("You have already applied to this job");
        }
        if (coverLetter != null && coverLetter.length() > 4000) {
            throw ApiException.badRequest("Cover letter must be 4000 characters or fewer");
        }
        User candidate = users.findById(candidateId).orElseThrow(() -> ApiException.notFound("Candidate not found"));

        Application app = new Application();
        app.job = job;
        app.candidate = candidate;
        app.resume = resume;
        app.coverLetter = coverLetter == null || coverLetter.isBlank() ? null : coverLetter.trim();
        app.status = ApplicationStatus.APPLIED;
        applications.save(app);

        recordHistory(app, null, ApplicationStatus.APPLIED, candidate, "Application submitted");
        MatchResult result = matching.computeAndSave(app.id, job, resume, candidateId);
        app.matchScore = result.overallScore;
        applications.save(app);

        notifications.notify(job.recruiter.id, "New application",
                candidate.fullName + " applied to " + job.title, "APPLICATION", "/recruiter/applications/" + app.id);
        audit.record(candidateId, "APPLICATION_SUBMITTED", "APPLICATION", app.id.toString(),
                Map.of("jobId", jobId.toString()));
        return detail(app, true);
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> listMine(UUID candidateId, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), clamp(size, 1, 50), Sort.by(Sort.Order.desc("createdAt")));
        Page<Application> result = applications.findByCandidateId(candidateId, pageable);
        return PageResponse.from(result, a -> detail(a, false));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getForUser(UUID applicationId, UUID userId, boolean admin) {
        Application app = load(applicationId);
        boolean candidate = app.candidate.id.equals(userId);
        boolean recruiter = app.job.recruiter.id.equals(userId);
        if (!candidate && !recruiter && !admin) {
            // Do not reveal whether the record exists.
            throw ApiException.notFound("Application not found");
        }
        Map<String, Object> dto = detail(app, true);
        dto.put("history", history.findByApplicationIdOrderByCreatedAtAsc(applicationId).stream().map(h -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", h.id);
            m.put("fromStatus", h.fromStatus);
            m.put("toStatus", h.toStatus);
            m.put("note", h.note);
            m.put("createdAt", h.createdAt);
            return m;
        }).toList());
        matchResults.findFirstByApplicationIdOrderByCreatedAtDesc(applicationId)
                .ifPresent(mr -> dto.put("match", matching.toDto(mr)));
        return dto;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> listForJob(UUID recruiterId, UUID jobId, ApplicationStatus status,
                                                        String query, String skill, int page, int size) {
        ownedJob(recruiterId, jobId);
        Pageable pageable = PageRequest.of(Math.max(0, page), clamp(size, 1, 50), Sort.by(Sort.Order.desc("matchScore").nullsLast()));
        Page<Application> result = applications.findForJob(jobId, status, blankToNull(query), blankToNull(skill), pageable);
        return PageResponse.from(result, a -> detail(a, false));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> pipelineForJob(UUID recruiterId, UUID jobId) {
        ownedJob(recruiterId, jobId);
        return applications.findByJobIdOrderByCreatedAtDesc(jobId).stream().map(a -> detail(a, false)).toList();
    }

    @Transactional
    public Map<String, Object> changeStatus(UUID recruiterId, UUID applicationId, ApplicationStatus target, String note) {
        if (target == null) throw ApiException.badRequest("Target status is required");
        if (target == ApplicationStatus.WITHDRAWN) {
            throw ApiException.badRequest("Only the candidate can withdraw an application");
        }
        Application app = load(applicationId);
        if (!app.job.recruiter.id.equals(recruiterId)) {
            throw ApiException.forbidden("You can only manage applications for your own jobs");
        }
        if (app.status == target) {
            throw ApiException.badRequest("Application is already in status " + target);
        }
        if (!TRANSITIONS.getOrDefault(app.status, Set.of()).contains(target)) {
            throw ApiException.badRequest("Cannot move an application from " + app.status + " to " + target);
        }
        ApplicationStatus from = app.status;
        app.status = target;
        applications.save(app);
        User actor = users.findById(recruiterId).orElse(null);
        recordHistory(app, from, target, actor, note);
        notifications.notify(app.candidate.id, "Application update",
                "Your application for " + app.job.title + " moved to " + humanize(target),
                "STATUS", "/candidate/applications/" + app.id);
        audit.record(recruiterId, "APPLICATION_STATUS_CHANGED", "APPLICATION", app.id.toString(),
                Map.of("from", from.name(), "to", target.name()));
        return detail(app, true);
    }

    @Transactional
    public Map<String, Object> withdraw(UUID candidateId, UUID applicationId, String note) {
        Application app = load(applicationId);
        if (!app.candidate.id.equals(candidateId)) {
            throw ApiException.notFound("Application not found");
        }
        if (!TRANSITIONS.getOrDefault(app.status, Set.of()).contains(ApplicationStatus.WITHDRAWN)) {
            throw ApiException.badRequest("This application can no longer be withdrawn");
        }
        ApplicationStatus from = app.status;
        app.status = ApplicationStatus.WITHDRAWN;
        applications.save(app);
        recordHistory(app, from, ApplicationStatus.WITHDRAWN, app.candidate, note == null ? "Withdrawn by candidate" : note);
        notifications.notify(app.job.recruiter.id, "Application withdrawn",
                app.candidate.fullName + " withdrew from " + app.job.title, "APPLICATION",
                "/recruiter/applications/" + app.id);
        audit.record(candidateId, "APPLICATION_WITHDRAWN", "APPLICATION", app.id.toString(), Map.of());
        return detail(app, true);
    }

    /** Recruiter-triggered re-run of the match for one application. */
    @Transactional
    public Map<String, Object> rematch(UUID recruiterId, UUID applicationId) {
        Application app = load(applicationId);
        if (!app.job.recruiter.id.equals(recruiterId)) {
            throw ApiException.forbidden("You can only manage applications for your own jobs");
        }
        MatchResult result = matching.computeAndSave(app.id, app.job, app.resume, app.candidate.id);
        app.matchScore = result.overallScore;
        applications.save(app);
        audit.record(recruiterId, "MATCH_RECOMPUTED", "APPLICATION", app.id.toString(), Map.of("engine", result.engine));
        return matching.toDto(result);
    }

    @Transactional(readOnly = true)
    public MatchResult latestMatch(UUID applicationId) {
        return matchResults.findFirstByApplicationIdOrderByCreatedAtDesc(applicationId).orElse(null);
    }

    /** Recruiter job-ownership check. */
    public Job ownedJob(UUID recruiterId, UUID jobId) {
        Job job = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("Job not found"));
        if (job.recruiter == null || !job.recruiter.id.equals(recruiterId)) {
            throw ApiException.forbidden("You can only view applications for your own jobs");
        }
        return job;
    }

    public Application load(UUID id) {
        return applications.findDetailedById(id).orElseThrow(() -> ApiException.notFound("Application not found"));
    }

    public Map<String, Object> detail(Application app, boolean full) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", app.id);
        m.put("status", app.status);
        m.put("createdAt", app.createdAt);
        m.put("updatedAt", app.updatedAt);
        m.put("matchScore", app.matchScore);
        m.put("candidate", Map.of(
                "id", app.candidate.id,
                "fullName", app.candidate.fullName,
                "email", app.candidate.email));
        Map<String, Object> job = new LinkedHashMap<>();
        job.put("id", app.job.id);
        job.put("title", app.job.title);
        job.put("company", app.job.company);
        job.put("location", app.job.location);
        job.put("status", app.job.status);
        job.put("recruiterId", app.job.recruiter.id);
        m.put("job", job);
        Map<String, Object> resume = new LinkedHashMap<>();
        resume.put("id", app.resume.id);
        resume.put("fileName", app.resume.fileName);
        m.put("resume", resume);
        if (full) {
            m.put("coverLetter", app.coverLetter);
            m.put("resumeText", app.resume.rawText);
            m.put("parsedResume", app.resume.parsedData);
            m.put("allowedNextStatuses", TRANSITIONS.getOrDefault(app.status, Set.of()).stream()
                    .filter(s -> s != ApplicationStatus.WITHDRAWN).map(Enum::name).toList());
        } else {
            matchResults.findFirstByApplicationIdOrderByCreatedAtDesc(app.id).ifPresent(mr -> {
                m.put("matchedSkills", mr.matchedSkills);
                m.put("missingSkills", mr.missingSkills);
                m.put("needsReview", mr.needsReview);
            });
        }
        return m;
    }

    private void recordHistory(Application app, ApplicationStatus from, ApplicationStatus to, User actor, String note) {
        ApplicationStatusHistory h = new ApplicationStatusHistory();
        h.application = app;
        h.fromStatus = from;
        h.toStatus = to;
        h.changedBy = actor;
        h.note = note == null || note.isBlank() ? null : note.trim();
        history.save(h);
    }

    public static String humanize(ApplicationStatus status) {
        return status.name().replace('_', ' ').toLowerCase();
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}

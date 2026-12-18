package com.hiresense.interview;

import com.hiresense.application.Application;
import com.hiresense.application.ApplicationService;
import com.hiresense.application.ApplicationStatus;
import com.hiresense.audit.AuditService;
import com.hiresense.common.ApiException;
import com.hiresense.notification.NotificationService;
import com.hiresense.user.User;
import com.hiresense.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InterviewService {
    public record ScheduleRequest(Instant scheduledAt, Integer durationMinutes, String mode,
                                  String locationOrLink, String notes) {}

    private final InterviewRepository interviews;
    private final ApplicationService applications;
    private final UserRepository users;
    private final NotificationService notifications;
    private final AuditService audit;

    public InterviewService(InterviewRepository interviews, ApplicationService applications, UserRepository users,
                            NotificationService notifications, AuditService audit) {
        this.interviews = interviews;
        this.applications = applications;
        this.users = users;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional
    public Map<String, Object> schedule(UUID recruiterId, UUID applicationId, ScheduleRequest req, boolean admin) {
        Application app = applications.load(applicationId);
        requireRecruiterAccess(app, recruiterId, admin);
        if (req.scheduledAt() == null || req.scheduledAt().isBefore(Instant.now().minus(1, ChronoUnit.MINUTES))) {
            throw ApiException.badRequest("Interview time must be in the future");
        }
        int duration = req.durationMinutes() == null ? 45 : req.durationMinutes();
        if (duration < 15 || duration > 240) {
            throw ApiException.badRequest("Interview duration must be between 15 and 240 minutes");
        }
        String mode = req.mode() == null ? "VIDEO" : req.mode().toUpperCase();
        if (!List.of("VIDEO", "PHONE", "ONSITE").contains(mode)) {
            throw ApiException.badRequest("Mode must be VIDEO, PHONE or ONSITE");
        }
        if (req.locationOrLink() != null && req.locationOrLink().length() > 500) {
            throw ApiException.badRequest("Location or link is too long");
        }
        if (app.status == ApplicationStatus.APPLIED || app.status == ApplicationStatus.UNDER_REVIEW) {
            applications.changeStatus(recruiterId, applicationId, ApplicationStatus.SHORTLISTED,
                    "Shortlisted to schedule an interview");
        }
        if (app.status == ApplicationStatus.SHORTLISTED) {
            applications.changeStatus(recruiterId, applicationId, ApplicationStatus.INTERVIEW_SCHEDULED, null);
        } else if (app.status != ApplicationStatus.INTERVIEW_SCHEDULED && app.status != ApplicationStatus.INTERVIEW_COMPLETED) {
            throw ApiException.badRequest("Interviews can only be scheduled for shortlisted applications");
        }

        Interview interview = new Interview();
        interview.application = app;
        interview.scheduledBy = users.getReferenceById(recruiterId);
        interview.scheduledAt = req.scheduledAt();
        interview.durationMinutes = duration;
        interview.mode = mode;
        interview.locationOrLink = blankToNull(req.locationOrLink());
        interview.notes = blankToNull(req.notes());
        interviews.save(interview);

        notifications.notify(app.candidate.id, "Interview scheduled",
                "An interview for " + app.job.title + " is scheduled for " + req.scheduledAt(),
                "INTERVIEW", "/candidate/applications/" + app.id);
        audit.record(recruiterId, "INTERVIEW_SCHEDULED", "INTERVIEW", interview.id.toString(),
                Map.of("applicationId", applicationId.toString(), "scheduledAt", req.scheduledAt().toString()));
        return dto(interview);
    }

    @Transactional
    public Map<String, Object> complete(UUID recruiterId, UUID interviewId, boolean admin) {
        Interview interview = interviews.findById(interviewId).orElseThrow(() -> ApiException.notFound("Interview not found"));
        Application app = interview.application;
        requireRecruiterAccess(app, recruiterId, admin);
        if (!"SCHEDULED".equals(interview.status)) {
            throw ApiException.badRequest("Only scheduled interviews can be completed");
        }
        interview.status = "COMPLETED";
        interviews.save(interview);
        if (app.status == ApplicationStatus.INTERVIEW_SCHEDULED) {
            applications.changeStatus(recruiterId, app.id, ApplicationStatus.INTERVIEW_COMPLETED, "Interview completed");
        }
        audit.record(recruiterId, "INTERVIEW_COMPLETED", "INTERVIEW", interviewId.toString(),
                Map.of("applicationId", app.id.toString()));
        return dto(interview);
    }

    @Transactional
    public Map<String, Object> cancel(UUID recruiterId, UUID interviewId, boolean admin) {
        Interview interview = interviews.findById(interviewId).orElseThrow(() -> ApiException.notFound("Interview not found"));
        requireRecruiterAccess(interview.application, recruiterId, admin);
        if (!"SCHEDULED".equals(interview.status)) {
            throw ApiException.badRequest("Only scheduled interviews can be cancelled");
        }
        interview.status = "CANCELLED";
        interviews.save(interview);
        notifications.notify(interview.application.candidate.id, "Interview cancelled",
                "The interview for " + interview.application.job.title + " was cancelled.",
                "INTERVIEW", "/candidate/applications/" + interview.application.id);
        audit.record(recruiterId, "INTERVIEW_CANCELLED", "INTERVIEW", interviewId.toString(), Map.of());
        return dto(interview);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listForRecruiter(UUID recruiterId) {
        return interviews.findByRecruiter(recruiterId).stream().map(this::dto).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listForCandidate(UUID candidateId) {
        return interviews.findByCandidate(candidateId).stream().map(this::dto).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listForApplication(UUID applicationId, UUID userId, boolean recruiterOrAdmin) {
        Application app = applications.load(applicationId);
        if (!recruiterOrAdmin && !app.candidate.id.equals(userId)) {
            throw ApiException.notFound("Application not found");
        }
        if (recruiterOrAdmin && !app.job.recruiter.id.equals(userId)) {
            throw ApiException.notFound("Application not found");
        }
        return interviews.findByApplicationIdOrderByScheduledAtDesc(applicationId).stream().map(this::dto).toList();
    }

    private void requireRecruiterAccess(Application app, UUID recruiterId, boolean admin) {
        if (!admin && !app.job.recruiter.id.equals(recruiterId)) {
            throw ApiException.forbidden("You can only manage interviews for your own jobs");
        }
    }

    public Map<String, Object> dto(Interview i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", i.id);
        m.put("applicationId", i.application.id);
        m.put("jobId", i.application.job.id);
        m.put("jobTitle", i.application.job.title);
        m.put("candidateId", i.application.candidate.id);
        m.put("candidateName", i.application.candidate.fullName);
        m.put("scheduledAt", i.scheduledAt);
        m.put("durationMinutes", i.durationMinutes);
        m.put("mode", i.mode);
        m.put("locationOrLink", i.locationOrLink);
        m.put("notes", i.notes);
        m.put("status", i.status);
        m.put("createdAt", i.createdAt);
        return m;
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}

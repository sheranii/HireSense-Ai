package com.hiresense.admin;

import com.hiresense.ai.AiClient;
import com.hiresense.audit.AuditLog;
import com.hiresense.audit.AuditLogRepository;
import com.hiresense.audit.AuditService;
import com.hiresense.audit.ReportedContent;
import com.hiresense.audit.ReportedContentRepository;
import com.hiresense.auth.RefreshTokenRepository;
import com.hiresense.common.ApiException;
import com.hiresense.common.ApiResponse;
import com.hiresense.common.PageResponse;
import com.hiresense.job.JobRepository;
import com.hiresense.application.ApplicationRepository;
import com.hiresense.resume.ResumeRepository;
import com.hiresense.user.Role;
import com.hiresense.user.RoleRepository;
import com.hiresense.user.User;
import com.hiresense.user.UserRepository;
import com.hiresense.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Administration and reports")
public class AdminController {
    public record UpdateUserRequest(Boolean enabled) {}

    public record UpdateRolesRequest(@NotEmpty List<@Pattern(regexp = "CANDIDATE|RECRUITER|ADMIN") String> roles) {}

    public record ReportRequest(UUID jobId, UUID applicationId,
                                @NotNull @Size(max = 80) String reason, @Size(max = 2000) String details) {}

    public record ResolveReportRequest(@NotNull @Pattern(regexp = "OPEN|DISMISSED|ACTIONED") String status) {}

    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final AuditLogRepository auditLogs;
    private final ReportedContentRepository reports;
    private final JobRepository jobs;
    private final ApplicationRepository applications;
    private final ResumeRepository resumes;
    private final AuditService audit;
    private final AiClient aiClient;

    public AdminController(UserRepository users, RoleRepository roles, RefreshTokenRepository refreshTokens,
                           AuditLogRepository auditLogs, ReportedContentRepository reports, JobRepository jobs,
                           ApplicationRepository applications, ResumeRepository resumes, AuditService audit,
                           AiClient aiClient) {
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.auditLogs = auditLogs;
        this.reports = reports;
        this.jobs = jobs;
        this.applications = applications;
        this.resumes = resumes;
        this.audit = audit;
        this.aiClient = aiClient;
    }

    @GetMapping("/admin/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<Map<String, Object>>> listUsers(@RequestParam(required = false) String role,
                                                                    @RequestParam(required = false) String q,
                                                                    @RequestParam(defaultValue = "0") int page,
                                                                    @RequestParam(defaultValue = "20") int size) {
        var result = users.search(blankToNull(role), blankToNull(q),
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50)), Sort.by(Sort.Order.desc("createdAt"))));
        return ApiResponse.ok(PageResponse.from(result, this::userDto));
    }

    @PatchMapping("/admin/users/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    @Operation(summary = "Enable or disable a user account")
    public ApiResponse<Map<String, Object>> setStatus(@AuthenticationPrincipal UserPrincipal principal,
                                                      @PathVariable UUID id, @Valid @RequestBody UpdateUserRequest req) {
        if (req.enabled() == null) throw ApiException.badRequest("enabled is required");
        User user = users.findById(id).orElseThrow(() -> ApiException.notFound("User not found"));
        if (user.id.equals(principal.getId()) && !req.enabled()) {
            throw ApiException.badRequest("You cannot disable your own account");
        }
        if (user.hasRole("ADMIN") && !req.enabled()) {
            throw ApiException.badRequest("Administrator accounts cannot be disabled through the API");
        }
        user.enabled = req.enabled();
        users.save(user);
        if (!user.enabled) refreshTokens.revokeAllForUser(user.id);
        audit.record(principal.getId(), user.enabled ? "USER_ENABLED" : "USER_DISABLED", "USER", user.id.toString(), Map.of());
        return ApiResponse.ok("User updated", userDto(user));
    }

    @PatchMapping("/admin/users/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ApiResponse<Map<String, Object>> setRoles(@AuthenticationPrincipal UserPrincipal principal,
                                                     @PathVariable UUID id, @Valid @RequestBody UpdateRolesRequest req) {
        User user = users.findById(id).orElseThrow(() -> ApiException.notFound("User not found"));
        Set<String> next = Set.copyOf(req.roles());
        if (user.hasRole("ADMIN") && !next.contains("ADMIN")) {
            throw ApiException.badRequest("Administrator role cannot be removed through the API");
        }
        user.roles.clear();
        for (String name : next) {
            Role role = roles.findByName(name).orElseThrow(() -> ApiException.badRequest("Unknown role " + name));
            user.roles.add(role);
        }
        users.save(user);
        refreshTokens.revokeAllForUser(user.id);
        audit.record(principal.getId(), "USER_ROLES_UPDATED", "USER", user.id.toString(), Map.of("roles", req.roles()));
        return ApiResponse.ok("Roles updated. The user must sign in again.", userDto(user));
    }

    @GetMapping("/admin/audit-logs")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<Map<String, Object>>> auditLogs(@RequestParam(required = false) String action,
                                                                    @RequestParam(required = false) UUID actorId,
                                                                    @RequestParam(defaultValue = "0") int page,
                                                                    @RequestParam(defaultValue = "25") int size) {
        var result = auditLogs.search(blankToNull(action), actorId,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)), Sort.by(Sort.Order.desc("createdAt"))));
        return ApiResponse.ok(PageResponse.from(result, a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.id);
            m.put("actorId", a.actorId);
            m.put("action", a.action);
            m.put("entityType", a.entityType);
            m.put("entityId", a.entityId);
            m.put("metadata", a.metadata);
            m.put("ipAddress", a.ipAddress);
            m.put("correlationId", a.correlationId);
            m.put("createdAt", a.createdAt);
            return m;
        }));
    }

    @GetMapping("/admin/reports")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<Map<String, Object>>> listReports(@RequestParam(required = false) String status,
                                                                      @RequestParam(defaultValue = "0") int page,
                                                                      @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50)), Sort.by(Sort.Order.desc("createdAt")));
        var result = status == null || status.isBlank()
                ? reports.findAll(pageable)
                : reports.findByStatus(status.toUpperCase(), pageable);
        return ApiResponse.ok(PageResponse.from(result, r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.id);
            m.put("reporterId", r.reporterId);
            m.put("jobId", r.jobId);
            m.put("applicationId", r.applicationId);
            m.put("reason", r.reason);
            m.put("details", r.details);
            m.put("status", r.status);
            m.put("createdAt", r.createdAt);
            return m;
        }));
    }

    @PatchMapping("/admin/reports/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ApiResponse<Map<String, Object>> resolveReport(@AuthenticationPrincipal UserPrincipal principal,
                                                          @PathVariable Long id, @Valid @RequestBody ResolveReportRequest req) {
        ReportedContent report = reports.findById(id).orElseThrow(() -> ApiException.notFound("Report not found"));
        report.status = req.status();
        reports.save(report);
        audit.record(principal.getId(), "REPORT_" + report.status, "REPORT", report.id.toString(), Map.of());
        return ApiResponse.ok("Report updated", Map.of("id", report.id, "status", report.status));
    }

    @PostMapping("/reports")
    @Operation(summary = "Report a job posting or an application")
    public ResponseEntity<ApiResponse<Map<String, Object>>> report(@AuthenticationPrincipal UserPrincipal principal,
                                                                   @Valid @RequestBody ReportRequest req) {
        if ((req.jobId() == null) == (req.applicationId() == null)) {
            throw ApiException.badRequest("Provide exactly one of jobId or applicationId");
        }
        if (req.jobId() != null && !jobs.existsById(req.jobId())) {
            throw ApiException.notFound("Job not found");
        }
        if (req.applicationId() != null) {
            var app = applications.findById(req.applicationId()).orElseThrow(() -> ApiException.notFound("Application not found"));
            if (!app.candidate.id.equals(principal.getId()) && !app.job.recruiter.id.equals(principal.getId())) {
                throw ApiException.notFound("Application not found");
            }
        }
        ReportedContent report = new ReportedContent();
        report.reporterId = principal.getId();
        report.jobId = req.jobId();
        report.applicationId = req.applicationId();
        report.reason = req.reason().trim();
        report.details = req.details() == null || req.details().isBlank() ? null : req.details().trim();
        reports.save(report);
        audit.record(principal.getId(), "CONTENT_REPORTED", "REPORT", report.id.toString(), Map.of("reason", report.reason));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Report submitted for review", Map.of("id", report.id, "status", report.status)));
    }

    @GetMapping("/admin/health")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Application and dependency health overview")
    public ApiResponse<Map<String, Object>> health() {
        Runtime rt = Runtime.getRuntime();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", "UP");
        m.put("aiService", aiClient.isHealthy() ? "UP" : "DOWN");
        m.put("database", "UP");
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("users", users.count());
        counts.put("jobs", jobs.count());
        counts.put("applications", applications.count());
        counts.put("resumes", resumes.count());
        m.put("counts", counts);
        Map<String, Object> jvm = new LinkedHashMap<>();
        jvm.put("uptimeSeconds", ManagementFactory.getRuntimeMXBean().getUptime() / 1000);
        jvm.put("heapUsedMb", (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024));
        jvm.put("heapMaxMb", rt.maxMemory() / (1024 * 1024));
        m.put("runtime", jvm);
        return ApiResponse.ok(m);
    }

    private Map<String, Object> userDto(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.id);
        m.put("email", u.email);
        m.put("fullName", u.fullName);
        m.put("enabled", u.enabled);
        m.put("roles", u.roles.stream().map(r -> r.name).sorted().toList());
        m.put("createdAt", u.createdAt);
        return m;
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}

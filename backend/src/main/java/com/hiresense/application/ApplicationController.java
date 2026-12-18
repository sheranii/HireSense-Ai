package com.hiresense.application;

import com.hiresense.common.ApiResponse;
import com.hiresense.common.PageResponse;
import com.hiresense.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Applications")
public class ApplicationController {
    public record ApplyRequest(@NotNull UUID jobId, @NotNull UUID resumeId, @Size(max = 4000) String coverLetter) {}

    public record StatusChangeRequest(
            @NotBlank @Pattern(regexp = "UNDER_REVIEW|SHORTLISTED|INTERVIEW_SCHEDULED|INTERVIEW_COMPLETED|OFFERED|REJECTED") String status,
            @Size(max = 1000) String note) {}

    public record WithdrawRequest(@Size(max = 500) String note) {}

    private final ApplicationService service;

    public ApplicationController(ApplicationService service) {
        this.service = service;
    }

    @PostMapping("/applications")
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Apply to a published job with one of your resumes")
    public ResponseEntity<ApiResponse<Map<String, Object>>> apply(@AuthenticationPrincipal UserPrincipal principal,
                                                                  @Valid @RequestBody ApplyRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Application submitted", service.apply(principal.getId(), req.jobId(), req.resumeId(), req.coverLetter())));
    }

    @GetMapping("/applications/mine")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ApiResponse<PageResponse<Map<String, Object>>> mine(@AuthenticationPrincipal UserPrincipal principal,
                                                               @RequestParam(defaultValue = "0") int page,
                                                               @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.listMine(principal.getId(), page, size));
    }

    @GetMapping("/applications/{id}")
    public ApiResponse<Map<String, Object>> get(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        return ApiResponse.ok(service.getForUser(id, principal.getId(), principal.hasRole("ADMIN")));
    }

    @PostMapping("/applications/{id}/withdraw")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ApiResponse<Map<String, Object>> withdraw(@AuthenticationPrincipal UserPrincipal principal,
                                                     @PathVariable UUID id,
                                                     @Valid @RequestBody(required = false) WithdrawRequest req) {
        return ApiResponse.ok("Application withdrawn", service.withdraw(principal.getId(), id, req == null ? null : req.note()));
    }

    @GetMapping("/recruiter/jobs/{jobId}/applications")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Search and filter applications for one of your jobs")
    public ApiResponse<PageResponse<Map<String, Object>>> forJob(@AuthenticationPrincipal UserPrincipal principal,
                                                                 @PathVariable UUID jobId,
                                                                 @RequestParam(required = false) ApplicationStatus status,
                                                                 @RequestParam(required = false) String q,
                                                                 @RequestParam(required = false) String skill,
                                                                 @RequestParam(defaultValue = "0") int page,
                                                                 @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.listForJob(principal.getId(), jobId, status, q, skill, page, size));
    }

    @GetMapping("/recruiter/jobs/{jobId}/pipeline")
    @PreAuthorize("hasRole('RECRUITER')")
    public ApiResponse<List<Map<String, Object>>> pipeline(@AuthenticationPrincipal UserPrincipal principal,
                                                           @PathVariable UUID jobId) {
        return ApiResponse.ok(service.pipelineForJob(principal.getId(), jobId));
    }

    @GetMapping("/recruiter/applications/{id}")
    @PreAuthorize("hasRole('RECRUITER')")
    public ApiResponse<Map<String, Object>> recruiterGet(@AuthenticationPrincipal UserPrincipal principal,
                                                         @PathVariable UUID id) {
        return ApiResponse.ok(service.getForUser(id, principal.getId(), false));
    }

    @PatchMapping("/recruiter/applications/{id}/status")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Move an application to a new recruitment stage")
    public ApiResponse<Map<String, Object>> changeStatus(@AuthenticationPrincipal UserPrincipal principal,
                                                         @PathVariable UUID id,
                                                         @Valid @RequestBody StatusChangeRequest req) {
        return ApiResponse.ok("Stage updated", service.changeStatus(principal.getId(), id,
                ApplicationStatus.valueOf(req.status()), req.note()));
    }

    @PostMapping("/recruiter/applications/{id}/rematch")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Recompute the explainable match for an application")
    public ApiResponse<Map<String, Object>> rematch(@AuthenticationPrincipal UserPrincipal principal,
                                                    @PathVariable UUID id) {
        return ApiResponse.ok("Match recomputed", service.rematch(principal.getId(), id));
    }
}

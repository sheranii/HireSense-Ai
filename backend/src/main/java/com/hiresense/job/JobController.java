package com.hiresense.job;

import com.hiresense.common.ApiResponse;
import com.hiresense.common.PageResponse;
import com.hiresense.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/jobs")
@Tag(name = "Jobs")
public class JobController {
    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @GetMapping
    @Operation(summary = "Search published jobs")
    public ApiResponse<PageResponse<Map<String, Object>>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) Boolean remote,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(jobService.searchPublished(q, location, remote, level, type, sort, page, size));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Jobs owned by the signed-in recruiter")
    public ApiResponse<PageResponse<Map<String, Object>>> mine(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(jobService.listMine(principal.getId(), page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a published job, or any job for its owner")
    public ApiResponse<Map<String, Object>> get(@PathVariable UUID id,
                                                @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(jobService.getVisible(id, principal == null ? null : principal.getId(),
                principal != null && (principal.hasRole("ADMIN") || principal.hasRole("RECRUITER"))));
    }

    @PostMapping
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Create a draft job")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@AuthenticationPrincipal UserPrincipal principal,
                                                                   @Valid @RequestBody JobDtos.JobRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Draft created", jobService.create(principal.getId(), request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Update a job you own")
    public ApiResponse<Map<String, Object>> update(@AuthenticationPrincipal UserPrincipal principal,
                                                   @PathVariable UUID id,
                                                   @Valid @RequestBody JobDtos.JobRequest request) {
        return ApiResponse.ok("Job updated", jobService.update(principal.getId(), id, request));
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasRole('RECRUITER')")
    public ApiResponse<Map<String, Object>> publish(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        return ApiResponse.ok("Job published", jobService.changeStatus(principal.getId(), id, "PUBLISHED"));
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasRole('RECRUITER')")
    public ApiResponse<Map<String, Object>> close(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        return ApiResponse.ok("Job closed", jobService.changeStatus(principal.getId(), id, "CLOSED"));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Delete a draft job with no applications")
    public ApiResponse<Void> delete(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        jobService.deleteDraft(principal.getId(), id);
        return ApiResponse.ok("Draft deleted", null);
    }

    @GetMapping("/skills/taxonomy")
    @Operation(summary = "Skill taxonomy for pickers and filters")
    public ApiResponse<List<Map<String, Object>>> skills() {
        return ApiResponse.ok(jobService.skillTaxonomy());
    }
}

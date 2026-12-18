package com.hiresense.interview;

import com.hiresense.common.ApiResponse;
import com.hiresense.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Interviews")
public class InterviewController {
    private final InterviewService service;

    public InterviewController(InterviewService service) {
        this.service = service;
    }

    @PostMapping("/recruiter/applications/{id}/interviews")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Schedule an interview and advance the application stage")
    public ApiResponse<Map<String, Object>> schedule(@AuthenticationPrincipal UserPrincipal principal,
                                                     @PathVariable UUID id,
                                                     @RequestBody InterviewService.ScheduleRequest req) {
        return ApiResponse.ok("Interview scheduled", service.schedule(principal.getId(), id, req, principal.hasRole("ADMIN")));
    }

    @PostMapping("/recruiter/interviews/{id}/complete")
    @PreAuthorize("hasAnyRole('RECRUITER','ADMIN')")
    public ApiResponse<Map<String, Object>> complete(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        return ApiResponse.ok("Interview marked as completed", service.complete(principal.getId(), id, principal.hasRole("ADMIN")));
    }

    @PostMapping("/recruiter/interviews/{id}/cancel")
    @PreAuthorize("hasAnyRole('RECRUITER','ADMIN')")
    public ApiResponse<Map<String, Object>> cancel(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        return ApiResponse.ok("Interview cancelled", service.cancel(principal.getId(), id, principal.hasRole("ADMIN")));
    }

    @GetMapping("/interviews")
    @Operation(summary = "Interviews visible to the current user")
    public ApiResponse<List<Map<String, Object>>> list(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal.hasRole("RECRUITER")) {
            return ApiResponse.ok(service.listForRecruiter(principal.getId()));
        }
        return ApiResponse.ok(service.listForCandidate(principal.getId()));
    }

    @GetMapping("/applications/{id}/interviews")
    public ApiResponse<List<Map<String, Object>>> forApplication(@AuthenticationPrincipal UserPrincipal principal,
                                                                 @PathVariable UUID id) {
        return ApiResponse.ok(service.listForApplication(id, principal.getId(), principal.hasRole("RECRUITER")));
    }
}

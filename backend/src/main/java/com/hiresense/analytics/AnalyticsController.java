package com.hiresense.analytics;

import com.hiresense.common.ApiResponse;
import com.hiresense.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboards")
public class AnalyticsController {
    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping("/candidate")
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Candidate dashboard metrics")
    public ApiResponse<Map<String, Object>> candidate(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(analytics.candidateDashboard(principal.getId()));
    }

    @GetMapping("/recruiter")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Recruiter dashboard metrics")
    public ApiResponse<Map<String, Object>> recruiter(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(analytics.recruiterDashboard(principal.getId()));
    }
}

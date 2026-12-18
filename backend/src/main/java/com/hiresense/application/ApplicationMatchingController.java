package com.hiresense.application;

import com.hiresense.common.ApiException;
import com.hiresense.common.ApiResponse;
import com.hiresense.job.Job;
import com.hiresense.job.JobRepository;
import com.hiresense.matching.MatchingService;
import com.hiresense.matching.RecommendationService;
import com.hiresense.resume.Resume;
import com.hiresense.resume.ResumeService;
import com.hiresense.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Matching")
public class ApplicationMatchingController {
    private final JobRepository jobs;
    private final ResumeService resumeService;
    private final MatchingService matching;
    private final ApplicationService applicationService;
    private final RecommendationService recommendationService;

    public ApplicationMatchingController(JobRepository jobs, ResumeService resumeService, MatchingService matching,
                                         ApplicationService applicationService,
                                         RecommendationService recommendationService) {
        this.jobs = jobs;
        this.resumeService = resumeService;
        this.matching = matching;
        this.applicationService = applicationService;
        this.recommendationService = recommendationService;
    }

    @GetMapping("/jobs/{jobId}/match-preview")
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Preview how the candidate's primary resume matches a job, without applying")
    public ApiResponse<Map<String, Object>> preview(@AuthenticationPrincipal UserPrincipal principal,
                                                    @PathVariable UUID jobId) {
        Job job = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("Job not found"));
        Resume resume = resumeService.primaryResume(principal.getId())
                .orElseThrow(() -> ApiException.badRequest("Upload a resume first to see your match"));
        return ApiResponse.ok(matching.preview(job, resume, principal.getId()));
    }

    @GetMapping("/recruiter/applications/{id}/match")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Latest explainable match result for an application")
    public ApiResponse<Map<String, Object>> latest(@AuthenticationPrincipal UserPrincipal principal,
                                                   @PathVariable UUID id) {
        Application app = applicationService.load(id);
        if (!app.job.recruiter.id.equals(principal.getId())) {
            throw ApiException.notFound("Application not found");
        }
        MatchResult result = matching.latestFor(app.id);
        if (result == null) {
            throw ApiException.notFound("No match result exists yet. Recompute the match.");
        }
        return ApiResponse.ok(matching.toDto(result));
    }

    @GetMapping("/candidates/me/recommended-jobs")
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Published jobs ranked by skill overlap with the candidate profile")
    public ApiResponse<List<Map<String, Object>>> recommended(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(recommendationService.recommend(principal.getId()));
    }
}

package com.hiresense.interview;

import com.hiresense.common.ApiResponse;
import com.hiresense.matching.SkillGapService;
import com.hiresense.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
@RequestMapping("/api/v1/interview-prep")
@PreAuthorize("hasRole('CANDIDATE')")
@Tag(name = "Interview preparation and skill gap")
public class InterviewPrepController {
    public record GenerateRequest(@NotNull UUID jobId) {}

    public record FeedbackRequest(Integer selfRating, @Size(max = 2000) String notes) {}

    private final InterviewPrepService prepService;
    private final SkillGapService skillGapService;

    public InterviewPrepController(InterviewPrepService prepService, SkillGapService skillGapService) {
        this.prepService = prepService;
        this.skillGapService = skillGapService;
    }

    @PostMapping("/generate")
    @Operation(summary = "Generate role-specific interview questions from your resume and a job")
    public ApiResponse<Map<String, Object>> generate(@AuthenticationPrincipal UserPrincipal principal,
                                                     @Valid @RequestBody GenerateRequest req) {
        return ApiResponse.ok("Questions generated", prepService.generate(principal.getId(), req.jobId()));
    }

    @GetMapping("/history")
    public ApiResponse<List<Map<String, Object>>> history(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(prepService.history(principal.getId()));
    }

    @GetMapping("/questions")
    public ApiResponse<List<Map<String, Object>>> questions(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(prepService.questionHistory(principal.getId()));
    }

    @PatchMapping("/sessions/{id}")
    public ApiResponse<Map<String, Object>> feedback(@AuthenticationPrincipal UserPrincipal principal,
                                                     @PathVariable UUID id,
                                                     @Valid @RequestBody FeedbackRequest req) {
        return ApiResponse.ok("Feedback saved", prepService.feedback(principal.getId(), id, req.selfRating(), req.notes()));
    }

    @GetMapping("/skill-gap")
    @Operation(summary = "Compare your skills with a job and get a learning roadmap")
    public ApiResponse<Map<String, Object>> skillGap(@AuthenticationPrincipal UserPrincipal principal,
                                                     @RequestParam UUID jobId) {
        return ApiResponse.ok(skillGapService.analyze(principal.getId(), jobId));
    }
}

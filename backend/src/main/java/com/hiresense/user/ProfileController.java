package com.hiresense.user;

import com.hiresense.auth.AuthService;
import com.hiresense.auth.dto.AuthDtos.UserMe;
import com.hiresense.common.ApiException;
import com.hiresense.common.ApiResponse;
import com.hiresense.security.UserPrincipal;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/profile")
public class ProfileController {
    public record CandidateProfileDto(String headline, String location, String bio, BigDecimal yearsExperience,
                                      String phone, String linkedinUrl, String githubUrl) {}

    public record RecruiterProfileDto(String companyName, String jobTitle, String companyWebsite, String fullName, String email) {}

    public record UpdateProfileRequest(
            @Size(max = 150) String fullName,
            @Size(max = 160) String headline,
            @Size(max = 120) String location,
            @Size(max = 2000) String bio,
            @DecimalMin("0") @DecimalMax("60") BigDecimal yearsExperience,
            @Size(max = 40) String phone,
            @Size(max = 255) String linkedinUrl,
            @Size(max = 255) String githubUrl,
            @Size(max = 160) String companyName,
            @Size(max = 120) String jobTitle,
            @Size(max = 255) String companyWebsite
    ) {}

    private final UserRepository users;
    private final AuthService authService;
    private final EntityManager entityManager;

    public ProfileController(UserRepository users, AuthService authService, EntityManager entityManager) {
        this.users = users;
        this.authService = authService;
        this.entityManager = entityManager;
    }

    @GetMapping
    public ApiResponse<Object> get(@AuthenticationPrincipal UserPrincipal principal) {
        User user = users.findById(principal.getId()).orElseThrow(() -> ApiException.notFound("User not found"));
        if (user.hasRole("CANDIDATE")) {
            CandidateProfile p = entityManager.find(CandidateProfile.class, user.id);
            return ApiResponse.ok(new CandidateProfileDto(p.headline, p.location, p.bio, p.yearsExperience,
                    p.phone, p.linkedinUrl, p.githubUrl));
        }
        if (user.hasRole("RECRUITER")) {
            RecruiterProfile p = entityManager.find(RecruiterProfile.class, user.id);
            return ApiResponse.ok(new RecruiterProfileDto(p.companyName, p.jobTitle, p.companyWebsite,
                    user.fullName, user.email));
        }
        return ApiResponse.ok(authService.toMe(user));
    }

    @PatchMapping
    @Transactional
    public ApiResponse<UserMe> update(@AuthenticationPrincipal UserPrincipal principal,
                                      @Valid @RequestBody UpdateProfileRequest req) {
        User user = users.findById(principal.getId()).orElseThrow(() -> ApiException.notFound("User not found"));
        if (req.fullName() != null && !req.fullName().isBlank()) {
            user.fullName = req.fullName().trim();
        }
        if (user.hasRole("CANDIDATE")) {
            CandidateProfile p = entityManager.find(CandidateProfile.class, user.id);
            if (p == null) {
                p = new CandidateProfile();
                p.user = user;
                entityManager.persist(p);
            }
            if (req.headline() != null) p.headline = clean(req.headline());
            if (req.location() != null) p.location = clean(req.location());
            if (req.bio() != null) p.bio = clean(req.bio());
            if (req.yearsExperience() != null) p.yearsExperience = req.yearsExperience();
            if (req.phone() != null) p.phone = clean(req.phone());
            if (req.linkedinUrl() != null) p.linkedinUrl = safeUrl(req.linkedinUrl());
            if (req.githubUrl() != null) p.githubUrl = safeUrl(req.githubUrl());
            p.updatedAt = Instant.now();
            entityManager.merge(p);
        } else if (user.hasRole("RECRUITER")) {
            RecruiterProfile p = entityManager.find(RecruiterProfile.class, user.id);
            if (p == null) {
                p = new RecruiterProfile();
                p.user = user;
                entityManager.persist(p);
            }
            if (req.companyName() != null) p.companyName = clean(req.companyName());
            if (req.jobTitle() != null) p.jobTitle = clean(req.jobTitle());
            if (req.companyWebsite() != null) p.companyWebsite = safeUrl(req.companyWebsite());
            p.updatedAt = Instant.now();
            entityManager.merge(p);
        }
        users.save(user);
        return ApiResponse.ok("Profile updated", authService.toMe(user));
    }

    private String clean(String value) {
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String safeUrl(String value) {
        String v = clean(value);
        if (v == null) return null;
        if (!v.startsWith("https://") && !v.startsWith("http://")) {
            throw ApiException.badRequest("Links must start with http:// or https://");
        }
        return v;
    }
}

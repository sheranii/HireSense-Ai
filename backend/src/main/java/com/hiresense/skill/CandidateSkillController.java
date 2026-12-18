package com.hiresense.skill;

import com.hiresense.common.ApiException;
import com.hiresense.common.ApiResponse;
import com.hiresense.security.UserPrincipal;
import com.hiresense.user.User;
import com.hiresense.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/candidates/me/skills")
@PreAuthorize("hasRole('CANDIDATE')")
@Tag(name = "Candidate skills")
public class CandidateSkillController {
    public record SkillEntry(@NotBlank @Size(max = 80) String name,
                             @Pattern(regexp = "BEGINNER|INTERMEDIATE|ADVANCED|EXPERT") String proficiency) {}

    public record ReplaceSkillsRequest(@Size(max = 60) List<@Valid SkillEntry> skills) {}

    private final CandidateSkillRepository candidateSkills;
    private final SkillRepository skills;
    private final UserRepository users;

    public CandidateSkillController(CandidateSkillRepository candidateSkills, SkillRepository skills, UserRepository users) {
        this.candidateSkills = candidateSkills;
        this.skills = skills;
        this.users = users;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(candidateSkills.findByCandidateId(principal.getId()).stream().map(cs -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", cs.skill.name);
            m.put("category", cs.skill.category);
            m.put("proficiency", cs.proficiency);
            m.put("source", cs.source);
            return m;
        }).toList());
    }

    @PutMapping
    @Transactional
    @Operation(summary = "Replace the candidate's manually added skills")
    public ApiResponse<List<Map<String, Object>>> replace(@AuthenticationPrincipal UserPrincipal principal,
                                                          @Valid @RequestBody ReplaceSkillsRequest req) {
        User candidate = users.findById(principal.getId()).orElseThrow(() -> ApiException.notFound("User not found"));
        candidateSkills.deleteByCandidateIdAndSource(candidate.id, "MANUAL");
        candidateSkills.flush();
        List<Map<String, Object>> out = new ArrayList<>();
        if (req.skills() != null) {
            for (SkillEntry e : req.skills()) {
                String name = e.name().trim();
                if (name.isEmpty()) continue;
                Skill skill = skills.findByNameIgnoreCase(name).orElseGet(() -> {
                    String formatted = name.length() > 80 ? name.substring(0, 80) : name;
                    return skills.save(new Skill(formatted, "Custom", ""));
                });
                CandidateSkill.Id id = new CandidateSkill.Id(candidate.id, skill.id);
                CandidateSkill cs = candidateSkills.findById(id).orElseGet(() -> {
                    CandidateSkill x = new CandidateSkill();
                    x.id = id;
                    x.candidate = candidate;
                    x.skill = skill;
                    return x;
                });
                cs.source = "MANUAL";
                cs.proficiency = e.proficiency() == null ? "INTERMEDIATE" : e.proficiency();
                candidateSkills.save(cs);
            }
        }
        return list(principal);
    }
}

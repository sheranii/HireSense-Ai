package com.hiresense.matching;

import com.hiresense.application.ApplicationRepository;
import com.hiresense.job.Job;
import com.hiresense.job.JobRepository;
import com.hiresense.job.JobSkill;
import com.hiresense.job.JobSkillRepository;
import com.hiresense.skill.CandidateSkill;
import com.hiresense.skill.CandidateSkillRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Ranks open jobs for a candidate by transparent skill overlap. Used for the
 * "Recommended jobs" dashboard panel. No protected characteristics are used.
 */
@Service
public class RecommendationService {
    private final JobRepository jobs;
    private final JobSkillRepository jobSkills;
    private final CandidateSkillRepository candidateSkills;
    private final ApplicationRepository applications;

    public RecommendationService(JobRepository jobs, JobSkillRepository jobSkills,
                                 CandidateSkillRepository candidateSkills, ApplicationRepository applications) {
        this.jobs = jobs;
        this.jobSkills = jobSkills;
        this.candidateSkills = candidateSkills;
        this.applications = applications;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> recommend(UUID candidateId) {
        Set<String> mine = new HashSet<>();
        for (CandidateSkill cs : candidateSkills.findByCandidateId(candidateId)) {
            mine.add(cs.skill.name.toLowerCase(Locale.ROOT));
        }
        Set<UUID> applied = new HashSet<>();
        applications.findByCandidateIdOrderByCreatedAtDesc(candidateId).forEach(a -> applied.add(a.job.id));

        List<Map<String, Object>> scored = new ArrayList<>();
        for (Job job : jobs.findByStatusOrderByPublishedAtDesc("PUBLISHED")) {
            if (applied.contains(job.id)) continue;
            List<JobSkill> required = jobSkills.findByJobId(job.id);
            if (required.isEmpty()) continue;
            double total = 0, matched = 0;
            List<String> matchedNames = new ArrayList<>();
            List<String> missingNames = new ArrayList<>();
            for (JobSkill js : required) {
                double w = js.weight.doubleValue();
                total += w;
                if (mine.contains(js.skill.name.toLowerCase(Locale.ROOT))) {
                    matched += w;
                    matchedNames.add(js.skill.name);
                } else {
                    missingNames.add(js.skill.name);
                }
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", job.id);
            m.put("title", job.title);
            m.put("company", job.company);
            m.put("location", job.location);
            m.put("remote", job.remote);
            m.put("experienceLevel", job.experienceLevel);
            m.put("employmentType", job.employmentType);
            m.put("publishedAt", job.publishedAt);
            m.put("matchScore", Math.round(total == 0 ? 0 : matched / total * 1000.0) / 10.0);
            m.put("matchedSkills", matchedNames);
            m.put("missingSkills", missingNames);
            m.put("explanation", matchedNames.isEmpty()
                    ? "No required skills overlap yet. Add skills to your profile or resume for better recommendations."
                    : "Matches " + matchedNames.size() + " of " + required.size() + " listed skills: " + String.join(", ", matchedNames) + ".");
            scored.add(m);
        }
        scored.sort(Comparator.comparingDouble((Map<String, Object> m) -> ((Number) m.get("matchScore")).doubleValue()).reversed());
        return scored.stream().limit(6).toList();
    }
}

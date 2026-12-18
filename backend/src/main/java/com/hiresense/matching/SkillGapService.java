package com.hiresense.matching;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiresense.ai.AiClient;
import com.hiresense.common.ApiException;
import com.hiresense.job.Job;
import com.hiresense.job.JobRepository;
import com.hiresense.job.JobSkill;
import com.hiresense.job.JobSkillRepository;
import com.hiresense.resume.Resume;
import com.hiresense.resume.ResumeService;
import com.hiresense.skill.CandidateSkill;
import com.hiresense.skill.CandidateSkillRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class SkillGapService {
    private static final Logger log = LoggerFactory.getLogger(SkillGapService.class);

    private final AiClient ai;
    private final ObjectMapper mapper;
    private final JobRepository jobs;
    private final JobSkillRepository jobSkills;
    private final CandidateSkillRepository candidateSkills;
    private final ResumeService resumeService;

    public SkillGapService(AiClient ai, ObjectMapper mapper, JobRepository jobs, JobSkillRepository jobSkills,
                           CandidateSkillRepository candidateSkills, ResumeService resumeService) {
        this.ai = ai;
        this.mapper = mapper;
        this.jobs = jobs;
        this.jobSkills = jobSkills;
        this.candidateSkills = candidateSkills;
        this.resumeService = resumeService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> analyze(UUID candidateId, UUID jobId) {
        Job job = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("Job not found"));
        Set<String> mine = new HashSet<>();
        for (CandidateSkill cs : candidateSkills.findByCandidateId(candidateId)) {
            mine.add(cs.skill.name.toLowerCase(Locale.ROOT));
        }
        List<Map<String, Object>> matched = new ArrayList<>();
        List<Map<String, Object>> missing = new ArrayList<>();
        List<Map<String, Object>> jobSkillList = new ArrayList<>();
        for (JobSkill js : jobSkills.findByJobId(jobId)) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", js.skill.name);
            entry.put("required", js.required);
            entry.put("weight", js.weight);
            boolean has = mine.contains(js.skill.name.toLowerCase(Locale.ROOT));
            if (has) matched.add(entry); else missing.add(entry);
            Map<String, Object> payloadEntry = new LinkedHashMap<>(entry);
            payloadEntry.put("aliases", js.skill.aliases == null ? "" : js.skill.aliases);
            jobSkillList.add(payloadEntry);
        }
        Resume resume = resumeService.primaryResume(candidateId).orElse(null);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("resume_text", resume != null && resume.rawText != null ? resume.rawText : "");
        payload.put("job_title", job.title);
        payload.put("job_description", job.description);
        payload.put("job_skills", jobSkillList);
        payload.put("candidate_skills", new ArrayList<>(mine));

        Map<String, Object> result = null;
        String engine = "ai-service";
        var response = ai.skillGap(payload);
        if (response.isPresent()) {
            try {
                JsonNode node = response.get();
                engine = node.path("engine").asText("ai-service");
                result = mapper.convertValue(node, Map.class);
            } catch (Exception e) {
                log.warn("AI skill gap response could not be parsed, using fallback: {}", e.getMessage());
            }
        }
        if (result == null || result.get("roadmap") == null) {
            engine = "fallback";
            result = fallback(job, missing);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("jobId", job.id);
        out.put("jobTitle", job.title);
        out.put("matchedSkills", matched);
        out.put("missingSkills", missing.isEmpty() && result.get("missing_skills") instanceof List<?> l ? l : missing);
        out.put("learningPath", result.getOrDefault("learning_path", List.of()));
        out.put("roadmap", result.getOrDefault("roadmap", List.of()));
        out.put("projects", result.getOrDefault("projects", List.of()));
        out.put("engine", engine);
        return out;
    }

    private Map<String, Object> fallback(Job job, List<Map<String, Object>> missing) {
        List<Map<String, Object>> learningPath = new ArrayList<>();
        List<Map<String, Object>> roadmap = new ArrayList<>();
        List<Map<String, Object>> projects = new ArrayList<>();
        int phase = 1;
        for (Map<String, Object> m : missing) {
            String skill = String.valueOf(m.get("name"));
            boolean required = Boolean.TRUE.equals(m.get("required"));
            Map<String, Object> lp = new LinkedHashMap<>();
            lp.put("skill", skill);
            lp.put("priority", required ? "HIGH" : "MEDIUM");
            lp.put("topics", List.of(
                    skill + ": core concepts and terminology",
                    skill + ": hands-on guided practice and small exercises",
                    skill + ": common patterns, testing and pitfalls"));
            lp.put("resource_hint", "Official " + skill + " documentation, a free introductory course, and one small practice project.");
            learningPath.add(lp);

            Map<String, Object> phaseMap = new LinkedHashMap<>();
            phaseMap.put("phase", phase++);
            phaseMap.put("weeks", "1-2");
            phaseMap.put("focus", "Learn " + skill + " fundamentals");
            phaseMap.put("topics", List.of("Concepts and syntax", "Build a small demo", "Write a short summary of what you learned"));
            phaseMap.put("outcome", "A working demo that uses " + skill + " and a README that explains your design choices.");
            roadmap.add(phaseMap);

            if (projects.size() < 3) {
                Map<String, Object> p = new LinkedHashMap<>();
                p.put("title", "Mini project: apply " + skill);
                p.put("description", "Build a small, tested " + skill + " feature related to the " + job.title
                        + " role. Document the problem, the design, trade-offs and how you verified it. Add it to your resume and portfolio.");
                p.put("skills", List.of(skill));
                projects.add(p);
            }
        }
        if (roadmap.isEmpty()) {
            Map<String, Object> phaseMap = new LinkedHashMap<>();
            phaseMap.put("phase", 1);
            phaseMap.put("weeks", "1");
            phaseMap.put("focus", "Deepen your existing strengths");
            phaseMap.put("topics", List.of("System design for the role", "Mock interviews", "Portfolio polish"));
            phaseMap.put("outcome", "Ready for interviews with concrete, measurable project stories.");
            roadmap.add(phaseMap);
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("title", "Portfolio deep-dive");
            p.put("description", "Take your strongest existing project and add tests, monitoring and a clear architecture note.");
            p.put("skills", List.of());
            projects.add(p);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("learning_path", learningPath);
        result.put("roadmap", roadmap);
        result.put("projects", projects);
        return result;
    }
}

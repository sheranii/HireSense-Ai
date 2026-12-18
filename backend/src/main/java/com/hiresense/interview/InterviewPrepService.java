package com.hiresense.interview;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiresense.ai.AiClient;
import com.hiresense.audit.AuditService;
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
public class InterviewPrepService {
    private static final Logger log = LoggerFactory.getLogger(InterviewPrepService.class);

    private final AiClient ai;
    private final ObjectMapper mapper;
    private final JobRepository jobs;
    private final JobSkillRepository jobSkills;
    private final CandidateSkillRepository candidateSkills;
    private final ResumeService resumeService;
    private final InterviewQuestionRepository questions;
    private final PracticeSessionRepository sessions;
    private final AuditService audit;

    public InterviewPrepService(AiClient ai, ObjectMapper mapper, JobRepository jobs, JobSkillRepository jobSkills,
                                CandidateSkillRepository candidateSkills, ResumeService resumeService,
                                InterviewQuestionRepository questions, PracticeSessionRepository sessions,
                                AuditService audit) {
        this.ai = ai;
        this.mapper = mapper;
        this.jobs = jobs;
        this.jobSkills = jobSkills;
        this.candidateSkills = candidateSkills;
        this.resumeService = resumeService;
        this.questions = questions;
        this.sessions = sessions;
        this.audit = audit;
    }

    @Transactional
    public Map<String, Object> generate(UUID candidateId, UUID jobId) {
        Job job = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("Job not found"));
        Resume resume = resumeService.primaryResume(candidateId).orElse(null);
        List<String> mySkills = candidateSkills.findByCandidateId(candidateId).stream()
                .map(cs -> cs.skill.name).toList();
        List<JobSkill> required = jobSkills.findByJobId(jobId);
        Set<String> mine = new HashSet<>();
        mySkills.forEach(s -> mine.add(s.toLowerCase(Locale.ROOT)));
        List<String> missing = required.stream().map(js -> js.skill.name)
                .filter(n -> !mine.contains(n.toLowerCase(Locale.ROOT))).toList();
        List<String> relevant = required.stream().map(js -> js.skill.name)
                .filter(n -> mine.contains(n.toLowerCase(Locale.ROOT))).toList();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("resume_text", resume != null && resume.rawText != null ? resume.rawText : "");
        payload.put("job_title", job.title);
        payload.put("job_description", job.description);
        payload.put("skills", relevant.isEmpty() ? mySkills : relevant);
        payload.put("missing_skills", missing);
        payload.put("projects", resume != null && resume.parsedData != null
                ? resume.parsedData.getOrDefault("projects", List.of()) : List.of());

        String provider = "template";
        List<Map<String, Object>> generated = null;
        var response = ai.interviewQuestions(payload);
        if (response.isPresent()) {
            try {
                JsonNode node = response.get();
                provider = node.path("provider").asText("ai-service");
                List<Map<String, Object>> parsed = mapper.convertValue(node.path("questions"), List.class);
                if (parsed != null && !parsed.isEmpty()) generated = parsed;
            } catch (Exception e) {
                log.warn("AI interview questions could not be parsed, using template engine: {}", e.getMessage());
            }
        }
        if (generated == null) {
            provider = "template";
            generated = templateQuestions(job, relevant, missing, resume);
        }

        PracticeSession session = new PracticeSession();
        session.candidateId = candidateId;
        session.jobId = job.id;
        session.questionCount = generated.size();
        session.provider = provider;
        sessions.save(session);

        List<Map<String, Object>> saved = new ArrayList<>();
        for (Map<String, Object> q : generated) {
            InterviewQuestion entity = new InterviewQuestion();
            entity.candidateId = candidateId;
            entity.jobId = job.id;
            entity.category = normalizeCategory(q.get("category"));
            entity.question = String.valueOf(q.getOrDefault("question", "")).trim();
            entity.suggestedAnswer = String.valueOf(q.getOrDefault("suggested_answer", "")).trim();
            entity.explanation = q.get("explanation") == null ? null : String.valueOf(q.get("explanation"));
            entity.difficulty = String.valueOf(q.getOrDefault("difficulty", "MEDIUM")).toUpperCase(Locale.ROOT);
            if (entity.question.isEmpty() || entity.suggestedAnswer.isEmpty()) continue;
            if (entity.question.length() > 2000) entity.question = entity.question.substring(0, 2000);
            questions.save(entity);
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("id", entity.id);
            dto.put("category", entity.category);
            dto.put("question", entity.question);
            dto.put("suggestedAnswer", entity.suggestedAnswer);
            dto.put("explanation", entity.explanation);
            dto.put("difficulty", entity.difficulty);
            saved.add(dto);
        }
        session.questionCount = saved.size();
        sessions.save(session);
        audit.record(candidateId, "INTERVIEW_PREP_GENERATED", "PRACTICE_SESSION", session.id.toString(),
                Map.of("jobId", jobId.toString(), "provider", provider, "count", String.valueOf(saved.size())));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sessionId", session.id);
        out.put("jobId", job.id);
        out.put("jobTitle", job.title);
        out.put("provider", provider);
        out.put("questions", saved);
        out.put("createdAt", session.createdAt);
        return out;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> history(UUID candidateId) {
        return sessions.findByCandidateIdOrderByCreatedAtDesc(candidateId).stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.id);
            m.put("jobId", s.jobId);
            m.put("jobTitle", s.jobId == null ? null : jobs.findById(s.jobId).map(j -> j.title).orElse(null));
            m.put("questionCount", s.questionCount);
            m.put("provider", s.provider);
            m.put("selfRating", s.selfRating);
            m.put("notes", s.notes);
            m.put("createdAt", s.createdAt);
            return m;
        }).toList();
    }

    @Transactional
    public Map<String, Object> feedback(UUID candidateId, UUID sessionId, Integer rating, String notes) {
        PracticeSession s = sessions.findById(sessionId)
                .filter(x -> x.candidateId.equals(candidateId))
                .orElseThrow(() -> ApiException.notFound("Practice session not found"));
        if (rating != null) {
            if (rating < 1 || rating > 5) throw ApiException.badRequest("Rating must be between 1 and 5");
            s.selfRating = rating;
        }
        if (notes != null) {
            if (notes.length() > 2000) throw ApiException.badRequest("Notes are too long");
            s.notes = notes.isBlank() ? null : notes.trim();
        }
        sessions.save(s);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.id);
        m.put("selfRating", s.selfRating);
        m.put("notes", s.notes);
        return m;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> questionHistory(UUID candidateId) {
        return questions.findByCandidateIdOrderByCreatedAtDesc(candidateId).stream().map(q -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", q.id);
            m.put("jobId", q.jobId);
            m.put("category", q.category);
            m.put("question", q.question);
            m.put("suggestedAnswer", q.suggestedAnswer);
            m.put("explanation", q.explanation);
            m.put("difficulty", q.difficulty);
            m.put("createdAt", q.createdAt);
            return m;
        }).toList();
    }

    private String normalizeCategory(Object raw) {
        String c = raw == null ? "TECHNICAL" : String.valueOf(raw).toUpperCase(Locale.ROOT);
        return switch (c) {
            case "DSA", "ALGORITHM", "ALGORITHMS", "CODING" -> "DSA";
            case "PROJECT", "PROJECTS", "EXPERIENCE" -> "PROJECT";
            case "BEHAVIORAL", "BEHAVIOUR", "HR" -> "BEHAVIORAL";
            default -> "TECHNICAL";
        };
    }

    /** Deterministic question generator. Works with no external AI provider. */
    private List<Map<String, Object>> templateQuestions(Job job, List<String> relevant, List<String> missing, Resume resume) {
        List<Map<String, Object>> out = new ArrayList<>();
        List<String> focus = new ArrayList<>(relevant);
        for (String m : missing) if (focus.size() < 4) focus.add(m);
        for (JobSkill js : jobSkills.findByJobId(job.id)) {
            if (focus.size() >= 4) break;
            if (!focus.contains(js.skill.name)) focus.add(js.skill.name);
        }
        if (focus.isEmpty()) focus.add("your strongest technical skill");

        for (int i = 0; i < Math.min(4, focus.size()); i++) {
            String skill = focus.get(i);
            boolean gap = missing.contains(skill);
            out.add(q("TECHNICAL",
                    "How would you use " + skill + " to solve a real problem in this " + job.title + " role? Explain your design choices and trade-offs.",
                    "Use the situation-task-action-result frame: describe a concrete problem, why " + skill
                            + " was the right tool, the main alternatives you rejected, one trade-off you accepted, and how you measured success.",
                    gap ? "This skill is listed in the job and not yet on your profile. Prepare a small project with it before the interview."
                            : "This skill is on your profile and in the job. Anchor the answer in real work you have done.",
                    gap ? "HIGH" : "MEDIUM"));
        }
        out.add(q("DSA",
                "Given an array of integers and a target sum, return the indices of two numbers that add up to the target. Describe an approach faster than O(n^2).",
                "Use a hash map from value to index. For each element x, check whether target - x is already in the map (O(1) average); if not, store x with its index. Time O(n), space O(n). Mention the brute-force O(n^2) baseline and why the hash map is better.",
                "Interviewers check whether you state assumptions, complexity and edge cases (duplicates, empty input, no solution).", "EASY"));
        out.add(q("DSA",
                "Design a least-recently-used (LRU) cache with O(1) get and put operations. Which data structures do you combine and why?",
                "Combine a hash map (key to node) with a doubly linked list (recency order). get moves the node to the front; put inserts at the front and evicts the tail when capacity is exceeded. Both operations are O(1).",
                "Explaining why a single structure is not enough shows depth.", "MEDIUM"));

        List<Map<String, Object>> projects = extractProjects(resume);
        if (projects.isEmpty()) {
            out.add(q("PROJECT", "Pick the project on your resume you are proudest of. What problem did it solve, what was your specific contribution, and what would you change now?",
                    "Name the problem, your role, the stack, one hard technical decision and the measured outcome. Finish with one concrete improvement.",
                    "Project questions test ownership and reflection, not just feature lists.", "MEDIUM"));
        } else {
            for (int i = 0; i < Math.min(3, projects.size()); i++) {
                Map<String, Object> p = projects.get(i);
                String name = String.valueOf(p.getOrDefault("name", "this project"));
                String desc = String.valueOf(p.getOrDefault("description", ""));
                out.add(q("PROJECT",
                        "Walk us through \"" + name + "\". What problem did it solve, what was your role, and which trade-offs did you make?",
                        "Summarise the project (" + (desc.length() > 140 ? desc.substring(0, 140) + "..." : desc)
                                + "). Explain the architecture, one hard bug or design decision, how you tested it, and what you would improve next.",
                        "Be ready for a follow-up on any technology you mention here.", "MEDIUM"));
            }
        }
        out.add(q("BEHAVIORAL", "Tell me about a time you disagreed with a teammate on a technical decision. How did you resolve it?",
                "Describe the situation briefly, how you listened to the other view, the data or prototype you used to compare options, the agreed decision, and what you learned about collaboration.",
                "They look for empathy, evidence-based reasoning and a healthy outcome.", "MEDIUM"));
        out.add(q("BEHAVIORAL", "Describe a project or task where you had to learn a new technology quickly. How did you approach it?",
                "Explain what you needed to learn and why, your learning plan (docs, small prototype, mentor feedback), how long it took, and the result you delivered.",
                "Shows learning speed and structure.", "MEDIUM"));
        out.add(q("BEHAVIORAL", "Tell me about a mistake you made that affected your team. What did you do next?",
                "Own the mistake without blaming others, explain the immediate fix, the root cause, the process change you introduced and how you verified it prevented repeats.",
                "Accountability and follow-through matter more than the mistake itself.", "MEDIUM"));
        return out;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> extractProjects(Resume resume) {
        if (resume == null || resume.parsedData == null) return List.of();
        Object p = resume.parsedData.get("projects");
        if (p instanceof List<?> list) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) out.add((Map<String, Object>) m);
                else if (o instanceof String s && !s.isBlank()) out.add(Map.of("name", s, "description", ""));
            }
            return out;
        }
        return List.of();
    }

    private Map<String, Object> q(String category, String question, String answer, String explanation, String difficulty) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("category", category);
        m.put("question", question);
        m.put("suggested_answer", answer);
        m.put("explanation", explanation);
        m.put("difficulty", difficulty);
        return m;
    }
}

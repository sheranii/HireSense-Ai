package com.hiresense.matching;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiresense.ai.AiClient;
import com.hiresense.application.MatchResult;
import com.hiresense.application.MatchResultRepository;
import com.hiresense.job.Job;
import com.hiresense.job.JobSkill;
import com.hiresense.job.JobSkillRepository;
import com.hiresense.resume.Resume;
import com.hiresense.skill.CandidateSkill;
import com.hiresense.skill.CandidateSkillRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Explainable hybrid job matching. The Python AI service performs the main
 * TF-IDF + weighted-skill analysis. If it is unavailable, an equivalent
 * deterministic fallback runs here. Personal data (name, email, phone, links,
 * location) is never sent to the matcher.
 */
@Service
public class MatchingService {
    private static final Logger log = LoggerFactory.getLogger(MatchingService.class);
    private static final Set<String> STOPWORDS = Set.of(
            "the", "and", "for", "with", "that", "this", "from", "are", "was", "were", "will", "have", "has",
            "you", "your", "our", "their", "they", "them", "into", "onto", "about", "over", "under", "using",
            "used", "use", "work", "working", "role", "team", "job", "candidate", "experience", "years", "year",
            "strong", "good", "plus", "must", "should", "can", "may", "who", "what", "when", "where", "which",
            "a", "an", "to", "of", "in", "on", "at", "by", "as", "is", "be", "or", "we", "it", "not", "all",
            "well", "also", "more", "most", "than", "then", "there", "these", "those", "such", "per", "etc");

    private final AiClient ai;
    private final ObjectMapper mapper;
    private final JobSkillRepository jobSkills;
    private final CandidateSkillRepository candidateSkills;
    private final MatchResultRepository matchResults;

    public MatchingService(AiClient ai, ObjectMapper mapper, JobSkillRepository jobSkills,
                           CandidateSkillRepository candidateSkills, MatchResultRepository matchResults) {
        this.ai = ai;
        this.mapper = mapper;
        this.jobSkills = jobSkills;
        this.candidateSkills = candidateSkills;
        this.matchResults = matchResults;
    }

    public Map<String, Object> buildPayload(Job job, Resume resume, UUID candidateId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("resume_text", resume != null && resume.rawText != null ? resume.rawText : "");
        String jobText = job.title + "\n" + job.description + "\n"
                + (job.responsibilities == null ? "" : job.responsibilities);
        payload.put("job_text", jobText);
        List<Map<String, Object>> js = new ArrayList<>();
        for (JobSkill s : jobSkills.findByJobId(job.id)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", s.skill.name);
            m.put("aliases", s.skill.aliases == null ? "" : s.skill.aliases);
            m.put("weight", s.weight);
            m.put("required", s.required);
            js.add(m);
        }
        payload.put("job_skills", js);
        List<Map<String, Object>> cs = new ArrayList<>();
        if (candidateId != null) {
            for (CandidateSkill s : candidateSkills.findByCandidateId(candidateId)) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", s.skill.name);
                m.put("aliases", s.skill.aliases == null ? "" : s.skill.aliases);
                m.put("proficiency", s.proficiency);
                m.put("source", s.source);
                cs.add(m);
            }
        }
        payload.put("candidate_skills", cs);
        if (resume != null && resume.parsedData != null) {
            payload.put("projects", resume.parsedData.getOrDefault("projects", List.of()));
            payload.put("certifications", resume.parsedData.getOrDefault("certifications", List.of()));
        }
        return payload;
    }

    /** Runs the match and stores the result row. */
    public MatchResult computeAndSave(UUID applicationId, Job job, Resume resume, UUID candidateId) {
        Map<String, Object> payload = buildPayload(job, resume, candidateId);
        MatchOutcome outcome = evaluate(payload);
        MatchResult row = new MatchResult();
        row.applicationId = applicationId;
        row.jobId = job.id;
        row.candidateId = candidateId;
        row.overallScore = BigDecimal.valueOf(outcome.overall).setScale(2, RoundingMode.HALF_UP);
        row.skillScore = BigDecimal.valueOf(outcome.skillScore).setScale(2, RoundingMode.HALF_UP);
        row.textScore = BigDecimal.valueOf(outcome.textScore).setScale(2, RoundingMode.HALF_UP);
        row.semanticScore = outcome.semanticScore == null ? null
                : BigDecimal.valueOf(outcome.semanticScore).setScale(2, RoundingMode.HALF_UP);
        row.matchedSkills = outcome.matchedSkills;
        row.missingSkills = outcome.missingSkills;
        row.explanation = outcome.explanation;
        row.needsReview = true;
        row.engine = outcome.engine;
        matchResults.save(row);
        return row;
    }

    public Map<String, Object> preview(Job job, Resume resume, UUID candidateId) {
        MatchOutcome outcome = evaluate(buildPayload(job, resume, candidateId));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("overallScore", outcome.overall);
        out.put("skillScore", outcome.skillScore);
        out.put("textScore", outcome.textScore);
        out.put("semanticScore", outcome.semanticScore);
        out.put("matchedSkills", outcome.matchedSkills);
        out.put("missingSkills", outcome.missingSkills);
        out.put("explanation", outcome.explanation);
        out.put("needsReview", true);
        out.put("engine", outcome.engine);
        out.put("createdAt", Instant.now());
        return out;
    }

    public MatchResult latestFor(UUID applicationId) {
        return matchResults.findFirstByApplicationIdOrderByCreatedAtDesc(applicationId).orElse(null);
    }

    public Map<String, Object> toDto(MatchResult r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.id);
        m.put("applicationId", r.applicationId);
        m.put("jobId", r.jobId);
        m.put("overallScore", r.overallScore);
        m.put("skillScore", r.skillScore);
        m.put("textScore", r.textScore);
        m.put("semanticScore", r.semanticScore);
        m.put("matchedSkills", r.matchedSkills);
        m.put("missingSkills", r.missingSkills);
        m.put("explanation", r.explanation);
        m.put("needsReview", r.needsReview);
        m.put("engine", r.engine);
        m.put("createdAt", r.createdAt);
        return m;
    }

    record MatchOutcome(double overall, double skillScore, double textScore, Double semanticScore,
                                List<Map<String, Object>> matchedSkills, List<Map<String, Object>> missingSkills,
                                Map<String, Object> explanation, String engine) {}

    @SuppressWarnings("unchecked")
    MatchOutcome evaluate(Map<String, Object> payload) {
        var response = ai.match(payload);
        if (response.isPresent()) {
            try {
                return fromJson(response.get());
            } catch (Exception e) {
                log.warn("AI match response could not be parsed, using fallback: {}", e.getMessage());
            }
        }
        return localMatch(payload);
    }

    private MatchOutcome fromJson(JsonNode n) {
        double overall = n.path("overall_score").asDouble();
        double skill = n.path("skill_score").asDouble();
        double text = n.path("text_score").asDouble(0);
        double textNorm = text <= 1.0 ? text * 100.0 : text;
        Double semantic = n.hasNonNull("semantic_score") ? n.path("semantic_score").asDouble() : null;
        List<Map<String, Object>> matched = mapper.convertValue(n.path("matched_skills"), List.class);
        List<Map<String, Object>> missing = mapper.convertValue(n.path("missing_skills"), List.class);
        Map<String, Object> explanation = mapper.convertValue(n.path("explanation"), Map.class);
        String engine = n.path("engine").asText("ai-service");
        explanation.putIfAbsent("method", engine);
        return new MatchOutcome(round(overall), round(skill), round(textNorm), semantic,
                matched == null ? List.of() : matched, missing == null ? List.of() : missing, explanation, engine);
    }

    /** Deterministic fallback: weighted skill overlap + TF-IDF cosine similarity. */
    @SuppressWarnings("unchecked")
    MatchOutcome localMatch(Map<String, Object> payload) {
        String resumeText = String.valueOf(payload.getOrDefault("resume_text", ""));
        String jobText = String.valueOf(payload.getOrDefault("job_text", ""));
        List<Map<String, Object>> jobSkillList = (List<Map<String, Object>>) payload.getOrDefault("job_skills", List.of());
        List<Map<String, Object>> candSkillList = (List<Map<String, Object>>) payload.getOrDefault("candidate_skills", List.of());
        List<Map<String, Object>> projects = (List<Map<String, Object>>) payload.getOrDefault("projects", List.of());

        String resumeLower = resumeText.toLowerCase(Locale.ROOT);
        Set<String> candidateNames = new HashSet<>();
        for (Map<String, Object> cs : candSkillList) {
            candidateNames.add(String.valueOf(cs.get("name")).toLowerCase(Locale.ROOT));
        }
        Set<String> missingNames = new LinkedHashSet<>();
        List<Map<String, Object>> matched = new ArrayList<>();
        List<Map<String, Object>> missing = new ArrayList<>();
        double totalWeight = 0;
        double matchedWeight = 0;
        for (Map<String, Object> js : jobSkillList) {
            String name = String.valueOf(js.get("name"));
            double weight = js.get("weight") instanceof Number num ? num.doubleValue() : 1.0;
            boolean required = Boolean.TRUE.equals(js.get("required")) || js.get("required") == null;
            totalWeight += weight;
            boolean inSkills = candidateNames.contains(name.toLowerCase(Locale.ROOT));
            boolean inText = resumeLower.contains(name.toLowerCase(Locale.ROOT))
                    || aliasPresent(resumeLower, String.valueOf(js.getOrDefault("aliases", "")));
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", name);
            entry.put("required", required);
            entry.put("weight", weight);
            if (inSkills || inText) {
                matchedWeight += weight;
                entry.put("evidence", inSkills && inText ? "Listed in skills and found in resume text"
                        : inSkills ? "Listed in candidate skills" : "Found in resume text");
                matched.add(entry);
            } else {
                entry.put("evidence", "Not found in resume or skills");
                missing.add(entry);
                missingNames.add(name);
            }
        }
        double skillScore = totalWeight == 0 ? 0 : (matchedWeight / totalWeight) * 100.0;
        double cosine = cosine(resumeText, jobText);
        double textScore = cosine * 100.0;
        double overall = 0.65 * skillScore + 0.35 * textScore;

        List<String> relevantProjects = new ArrayList<>();
        Set<String> keywords = new HashSet<>();
        for (Map<String, Object> js : jobSkillList) keywords.add(String.valueOf(js.get("name")).toLowerCase(Locale.ROOT));
        for (Map<String, Object> p : projects) {
            String blob = (String.valueOf(p.getOrDefault("name", "")) + " " + String.valueOf(p.getOrDefault("description", ""))
                    + " " + String.valueOf(p.getOrDefault("technologies", ""))).toLowerCase(Locale.ROOT);
            for (String k : keywords) {
                if (blob.contains(k)) {
                    String name = String.valueOf(p.getOrDefault("name", "Project"));
                    if (!relevantProjects.contains(name)) relevantProjects.add(name);
                    break;
                }
            }
        }

        List<String> review = new ArrayList<>();
        if (missingNames.isEmpty()) review.add("All listed job skills were found. Confirm depth of experience in interview.");
        else review.add("Verify whether missing skills (" + String.join(", ", missingNames) + ") are truly absent or just not listed.");
        review.add("Scores are recommendations only. A human recruiter must review the full application.");
        review.add("Personal details were excluded from matching.");

        Map<String, Object> explanation = new LinkedHashMap<>();
        explanation.put("method", "fallback-tfidf");
        explanation.put("summary", String.format(Locale.ROOT,
                "Matched %.0f%% of weighted job skills and %.0f%% text similarity with the job description.",
                skillScore, textScore));
        explanation.put("matched_skills", matched.stream().map(m -> m.get("name")).toList());
        explanation.put("missing_skills", new ArrayList<>(missingNames));
        explanation.put("relevant_projects", relevantProjects);
        explanation.put("needs_manual_review", review);
        explanation.put("disclaimer", "Advisory score from a hybrid keyword and TF-IDF model. It is not a hiring decision.");
        return new MatchOutcome(round(overall), round(skillScore), round(textScore), null, matched, missing, explanation,
                "fallback-tfidf");
    }

    private boolean aliasPresent(String text, String aliases) {
        if (aliases == null || aliases.isBlank()) return false;
        for (String a : aliases.split("\\|")) {
            String t = a.trim().toLowerCase(Locale.ROOT);
            if (t.length() >= 2 && text.contains(t)) return true;
        }
        return false;
    }

    private double round(double v) {
        return Math.round(Math.max(0, Math.min(100, v)) * 100.0) / 100.0;
    }

    static double cosine(String a, String b) {
        Map<String, Integer> ta = termFreq(a);
        Map<String, Integer> tb = termFreq(b);
        if (ta.isEmpty() || tb.isEmpty()) return 0;
        Map<String, Double> va = tfidf(ta, tb);
        Map<String, Double> vb = tfidf(tb, ta);
        double dot = 0, na = 0, nb = 0;
        for (var e : va.entrySet()) {
            na += e.getValue() * e.getValue();
            Double other = vb.get(e.getKey());
            if (other != null) dot += e.getValue() * other;
        }
        for (double v : vb.values()) nb += v * v;
        if (na == 0 || nb == 0) return 0;
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    private static Map<String, Integer> termFreq(String text) {
        Map<String, Integer> tf = new HashMap<>();
        if (text == null) return tf;
        for (String tok : text.toLowerCase(Locale.ROOT).split("[^a-z0-9+#.]+")) {
            String t = tok.replaceAll("^[.]+|[.]+$", "");
            if (t.length() < 2 || STOPWORDS.contains(t)) continue;
            tf.merge(t, 1, Integer::sum);
        }
        return tf;
    }

    private static Map<String, Double> tfidf(Map<String, Integer> doc, Map<String, Integer> other) {
        Map<String, Double> v = new HashMap<>();
        int total = doc.values().stream().mapToInt(Integer::intValue).sum();
        if (total == 0) return v;
        for (var e : doc.entrySet()) {
            double tf = (double) e.getValue() / total;
            int df = other.containsKey(e.getKey()) ? 2 : 1;
            double idf = Math.log((2.0 + 1) / (df + 1.0)) + 1.0;
            v.put(e.getKey(), tf * idf);
        }
        return v;
    }

    static List<String> tokens(String text) {
        return text == null ? List.of() : Arrays.stream(text.toLowerCase(Locale.ROOT).split("\\s+")).toList();
    }
}

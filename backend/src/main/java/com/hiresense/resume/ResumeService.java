package com.hiresense.resume;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiresense.ai.AiClient;
import com.hiresense.application.ApplicationRepository;
import com.hiresense.application.ApplicationStatusHistoryRepository;
import com.hiresense.application.MatchResultRepository;
import com.hiresense.interview.InterviewRepository;
import com.hiresense.audit.AuditService;
import com.hiresense.common.ApiException;
import com.hiresense.config.AppProperties;
import com.hiresense.job.Job;
import com.hiresense.job.JobRepository;
import com.hiresense.skill.CandidateSkill;
import com.hiresense.skill.CandidateSkillRepository;
import com.hiresense.skill.Skill;
import com.hiresense.skill.SkillRepository;
import com.hiresense.user.User;
import com.hiresense.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class ResumeService {
    private static final Logger log = LoggerFactory.getLogger(ResumeService.class);

    private final ResumeRepository resumes;
    private final ResumeAnalysisRepository analyses;
    private final UserRepository users;
    private final JobRepository jobs;
    private final SkillRepository skills;
    private final CandidateSkillRepository candidateSkills;
    private final ResumeTextExtractor extractor;
    private final FileStorageService storage;
    private final ResumeFallback fallback;
    private final AiClient ai;
    private final AuditService audit;
    private final AppProperties properties;
    private final ObjectMapper mapper;
    private final ApplicationRepository applicationRepo;
    private final ApplicationStatusHistoryRepository historyRepo;
    private final MatchResultRepository matchRepo;
    private final InterviewRepository interviewRepo;

    public ResumeService(ResumeRepository resumes, ResumeAnalysisRepository analyses, UserRepository users,
                         JobRepository jobs, SkillRepository skills, CandidateSkillRepository candidateSkills,
                         ResumeTextExtractor extractor, FileStorageService storage, ResumeFallback fallback,
                         AiClient ai, AuditService audit, AppProperties properties, ObjectMapper mapper,
                         ApplicationRepository applicationRepo, ApplicationStatusHistoryRepository historyRepo,
                         MatchResultRepository matchRepo, InterviewRepository interviewRepo) {
        this.applicationRepo = applicationRepo;
        this.historyRepo = historyRepo;
        this.matchRepo = matchRepo;
        this.interviewRepo = interviewRepo;
        this.resumes = resumes;
        this.analyses = analyses;
        this.users = users;
        this.jobs = jobs;
        this.skills = skills;
        this.candidateSkills = candidateSkills;
        this.extractor = extractor;
        this.storage = storage;
        this.fallback = fallback;
        this.ai = ai;
        this.audit = audit;
        this.properties = properties;
        this.mapper = mapper;
    }

    @Transactional
    public Map<String, Object> upload(UUID candidateId, MultipartFile file, boolean consent) {
        if (!consent) {
            throw ApiException.badRequest("Consent is required before a resume can be processed");
        }
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Choose a PDF or DOCX file to upload");
        }
        long maxBytes = properties.upload().maxSizeMb() * 1024L * 1024L;
        if (file.getSize() > maxBytes) {
            throw ApiException.badRequest("File exceeds the " + properties.upload().maxSizeMb() + " MB limit");
        }
        String originalName = sanitizeName(file.getOriginalFilename());
        String lowerName = originalName.toLowerCase();
        if (!lowerName.endsWith(".pdf") && !lowerName.endsWith(".docx")) {
            throw ApiException.badRequest("Only PDF and DOCX resumes are supported");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("Could not read the uploaded file");
        }
        ResumeTextExtractor.FileType detected = extractor.detect(bytes);
        if (detected == null) {
            throw ApiException.badRequest("The file content does not match a PDF or DOCX document");
        }
        if (detected == ResumeTextExtractor.FileType.PDF && !lowerName.endsWith(".pdf")
                || detected == ResumeTextExtractor.FileType.DOCX && !lowerName.endsWith(".docx")) {
            throw ApiException.badRequest("File extension does not match the file content");
        }
        String text;
        try {
            text = extractor.extract(bytes, detected);
        } catch (ResumeTextExtractor.ResumeExtractionException e) {
            throw ApiException.badRequest(e.getMessage());
        }
        if (text.length() < 40) {
            throw ApiException.badRequest("The resume text is too short to analyse");
        }

        User candidate = users.findById(candidateId).orElseThrow(() -> ApiException.notFound("Candidate not found"));
        boolean first = resumes.countByCandidateId(candidateId) == 0;

        Resume resume = new Resume();
        resume.candidate = candidate;
        resume.fileName = originalName;
        resume.contentType = detected == ResumeTextExtractor.FileType.PDF
                ? "application/pdf" : "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        resume.fileSize = bytes.length;
        resume.storageKey = storage.store(candidateId, bytes);
        resume.rawText = text;
        resume.consentedAt = Instant.now();
        resume.primary = first;
        resumes.save(resume);

        Map<String, Object> parsed = parseText(text);
        resume.parsedData = parsed;
        resumes.save(resume);

        syncSkills(candidate, parsed);
        runAnalysis(resume, text, null);
        audit.record(candidateId, "RESUME_UPLOADED", "RESUME", resume.id.toString(),
                Map.of("fileName", originalName, "engine", String.valueOf(parsed.get("engine"))));
        return toDto(resume, true);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(UUID candidateId) {
        return resumes.findByCandidateIdOrderByCreatedAtDesc(candidateId).stream()
                .map(r -> toDto(r, false)).toList();
    }

    public record Download(String fileName, byte[] bytes) {}

    @Transactional(readOnly = true)
    public Download download(UUID candidateId, UUID resumeId) {
        Resume resume = resumes.findByIdAndCandidateId(resumeId, candidateId)
                .orElseThrow(() -> ApiException.notFound("Resume not found"));
        return new Download(resume.fileName, storage.load(resume.storageKey));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(UUID candidateId, UUID resumeId) {
        Resume resume = resumes.findByIdAndCandidateId(resumeId, candidateId)
                .orElseThrow(() -> ApiException.notFound("Resume not found"));
        return toDto(resume, true);
    }

    @Transactional
    public Map<String, Object> analyze(UUID candidateId, UUID resumeId, UUID jobId) {
        Resume resume = resumes.findByIdAndCandidateId(resumeId, candidateId)
                .orElseThrow(() -> ApiException.notFound("Resume not found"));
        String jobDescription = null;
        if (jobId != null) {
            Job job = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("Job not found"));
            jobDescription = job.title + "\n" + job.description;
        }
        ResumeAnalysis analysis = runAnalysis(resume, resume.rawText, jobId, jobDescription);
        return analysisDto(analysis);
    }

    @Transactional
    public Map<String, Object> setPrimary(UUID candidateId, UUID resumeId) {
        List<Resume> all = resumes.findByCandidateIdOrderByCreatedAtDesc(candidateId);
        Resume target = all.stream().filter(r -> r.id.equals(resumeId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Resume not found"));
        for (Resume r : all) {
            r.primary = r.id.equals(target.id);
            resumes.save(r);
        }
        return toDto(target, true);
    }

    /** Removes the resume, its stored file, analyses and the skills extracted from it. */
    @Transactional
    public void delete(UUID candidateId, UUID resumeId) {
        Resume resume = resumes.findByIdAndCandidateId(resumeId, candidateId)
                .orElseThrow(() -> ApiException.notFound("Resume not found"));
        String key = resume.storageKey;
        int removedApplications = 0;
        for (var app : applicationRepo.findByResumeId(resumeId)) {
            interviewRepo.deleteByApplicationId(app.id);
            historyRepo.deleteByApplicationId(app.id);
            matchRepo.deleteByApplicationId(app.id);
            removedApplications++;
        }
        applicationRepo.deleteByResumeId(resumeId);
        applicationRepo.flush();
        analyses.deleteByResumeId(resumeId);
        analyses.flush();
        resumes.delete(resume);
        resumes.flush();
        storage.delete(key);
        audit.record(candidateId, "RESUME_DELETED", "RESUME", resumeId.toString(),
                Map.of("removedApplications", removedApplications));
    }

    @Transactional(readOnly = true)
    public Optional<Resume> primaryResume(UUID candidateId) {
        return resumes.findByCandidateIdOrderByCreatedAtDesc(candidateId).stream()
                .filter(r -> r.primary).findFirst()
                .or(() -> resumes.findByCandidateIdOrderByCreatedAtDesc(candidateId).stream().findFirst());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> analyzeLatest(UUID candidateId, UUID resumeId, UUID jobId) {
        return analyze(candidateId, resumeId, jobId);
    }

    @Transactional
    public ResumeAnalysis runAnalysis(Resume resume, String text, UUID jobId) {
        return runAnalysis(resume, text, jobId, null);
    }

    private ResumeAnalysis runAnalysis(Resume resume, String text, UUID jobId, String jobDescription) {
        Map<String, Object> result;
        Optional<JsonNode> aiResponse = ai.analyzeResume(text, jobDescription);
        if (aiResponse.isPresent()) {
            try {
                result = mapper.convertValue(aiResponse.get(), Map.class);
                result.putIfAbsent("engine", "ai-service");
            } catch (Exception e) {
                log.warn("Could not map AI analysis response: {}", e.getMessage());
                result = fallback.analyze(text, jobDescription, skills.findAllByOrderByNameAsc());
            }
        } else {
            result = fallback.analyze(text, jobDescription, skills.findAllByOrderByNameAsc());
        }
        Map<String, Object> breakdown = new LinkedHashMap<>(asMap(result.get("breakdown")));
        breakdown.put("engine", result.getOrDefault("engine", "fallback"));
        ResumeAnalysis analysis = new ResumeAnalysis();
        analysis.resume = resume;
        analysis.jobId = jobId;
        analysis.atsScore = clampScore(result.get("ats_score"));
        analysis.breakdown = breakdown;
        analysis.recommendations = asList(result.get("recommendations"));
        analyses.save(analysis);
        return analysis;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> parseText(String text) {
        Optional<JsonNode> aiResponse = ai.parseResume(text);
        if (aiResponse.isPresent()) {
            try {
                Map<String, Object> parsed = mapper.convertValue(aiResponse.get(), Map.class);
                if (parsed != null && parsed.get("skills") != null) {
                    parsed.putIfAbsent("engine", "ai-service");
                    return parsed;
                }
            } catch (Exception e) {
                log.warn("Could not map AI parse response: {}", e.getMessage());
            }
        }
        return fallback.parse(text, skills.findAllByOrderByNameAsc());
    }

    private void syncSkills(User candidate, Map<String, Object> parsed) {
        List<Skill> taxonomy = skills.findAllByOrderByNameAsc();
        Map<String, Skill> byName = new LinkedHashMap<>();
        for (Skill s : taxonomy) byName.put(s.name.toLowerCase(), s);

        List<String> parsedSkills = new ArrayList<>();
        if (parsed.get("skills") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof String s) parsedSkills.add(s);
                else if (o instanceof Map<?, ?> m && m.get("name") != null) parsedSkills.add(String.valueOf(m.get("name")));
            }
        }
        // Remove old extracted links, keep manually added ones.
        candidateSkills.deleteByCandidateIdAndSource(candidate.id, "RESUME");
        candidateSkills.flush();

        for (String name : parsedSkills) {
            String clean = name.trim();
            if (clean.isEmpty() || clean.length() > 80) continue;
            Skill skill = byName.get(clean.toLowerCase());
            if (skill == null) {
                skill = new Skill(clean, "Extracted", "");
                skills.save(skill);
                byName.put(clean.toLowerCase(), skill);
            }
            // Do not downgrade a manual entry for the same skill.
            if (candidateSkills.existsById(new CandidateSkill.Id(candidate.id, skill.id))) continue;
            CandidateSkill cs = new CandidateSkill();
            cs.id = new CandidateSkill.Id(candidate.id, skill.id);
            cs.candidate = candidate;
            cs.skill = skill;
            cs.source = "RESUME";
            candidateSkills.save(cs);
        }
    }

    public Map<String, Object> toDto(Resume resume, boolean includeDetail) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", resume.id);
        dto.put("fileName", resume.fileName);
        dto.put("contentType", resume.contentType);
        dto.put("fileSize", resume.fileSize);
        dto.put("isPrimary", resume.primary);
        dto.put("createdAt", resume.createdAt);
        dto.put("hasText", resume.rawText != null && !resume.rawText.isBlank());
        if (includeDetail) {
            dto.put("parsedData", resume.parsedData);
            ResumeAnalysis latest = analyses.findFirstByResumeIdOrderByCreatedAtDesc(resume.id).orElse(null);
            dto.put("latestAnalysis", latest == null ? null : analysisDto(latest));
        } else {
            dto.put("latestScore", analyses.findFirstByResumeIdOrderByCreatedAtDesc(resume.id)
                    .map(a -> a.atsScore).orElse(null));
        }
        return dto;
    }

    public Map<String, Object> analysisDto(ResumeAnalysis a) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", a.id);
        dto.put("resumeId", a.resume.id);
        dto.put("jobId", a.jobId);
        dto.put("atsScore", a.atsScore);
        dto.put("breakdown", a.breakdown);
        dto.put("recommendations", a.recommendations);
        dto.put("createdAt", a.createdAt);
        dto.put("engine", a.breakdown != null && a.breakdown.containsKey("engine") ? a.breakdown.get("engine") : "ai-service");
        return dto;
    }

    private String sanitizeName(String name) {
        if (name == null || name.isBlank()) return "resume";
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[^A-Za-z0-9 ._()-]", "_").trim();
        if (base.isEmpty()) base = "resume";
        return base.length() > 120 ? base.substring(base.length() - 120) : base;
    }

    private int clampScore(Object value) {
        if (value instanceof Number n) return Math.max(0, Math.min(100, n.intValue()));
        return 0;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    @SuppressWarnings("unchecked")
    private List<String> asList(Object value) {
        if (value instanceof List<?> list) {
            List<String> out = new ArrayList<>();
            for (Object o : list) out.add(o instanceof String s ? s : String.valueOf(o));
            return out;
        }
        return List.of();
    }
}

package com.hiresense.analytics;

import com.hiresense.application.Application;
import com.hiresense.application.ApplicationRepository;
import com.hiresense.application.ApplicationStatus;
import com.hiresense.application.MatchResult;
import com.hiresense.application.MatchResultRepository;
import com.hiresense.interview.InterviewRepository;
import com.hiresense.interview.InterviewService;
import com.hiresense.job.JobRepository;
import com.hiresense.job.JobSkillRepository;
import com.hiresense.matching.RecommendationService;
import com.hiresense.notification.NotificationService;
import com.hiresense.resume.ResumeAnalysis;
import com.hiresense.resume.ResumeAnalysisRepository;
import com.hiresense.resume.ResumeService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AnalyticsService {
    private final ResumeService resumeService;
    private final ResumeAnalysisRepository analyses;
    private final ApplicationRepository applications;
    private final MatchResultRepository matchResults;
    private final RecommendationService recommendations;
    private final NotificationService notifications;
    private final JobRepository jobs;
    private final JobSkillRepository jobSkills;
    private final InterviewRepository interviews;
    private final InterviewService interviewService;

    public AnalyticsService(ResumeService resumeService, ResumeAnalysisRepository analyses,
                            ApplicationRepository applications, MatchResultRepository matchResults,
                            RecommendationService recommendations, NotificationService notifications,
                            JobRepository jobs, JobSkillRepository jobSkills, InterviewRepository interviews,
                            InterviewService interviewService) {
        this.resumeService = resumeService;
        this.analyses = analyses;
        this.applications = applications;
        this.matchResults = matchResults;
        this.recommendations = recommendations;
        this.notifications = notifications;
        this.jobs = jobs;
        this.jobSkills = jobSkills;
        this.interviews = interviews;
        this.interviewService = interviewService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> candidateDashboard(UUID candidateId) {
        Map<String, Object> out = new LinkedHashMap<>();
        Integer resumeScore = resumeService.primaryResume(candidateId)
                .flatMap(r -> analyses.findFirstByResumeIdOrderByCreatedAtDesc(r.id))
                .map(a -> a.atsScore).orElse(null);
        out.put("resumeScore", resumeScore);

        List<Application> mine = applications.findByCandidateIdOrderByCreatedAtDesc(candidateId);
        out.put("totalApplications", mine.size());

        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (Application a : mine) counts.merge(a.status, 1L, Long::sum);
        List<Map<String, Object>> distribution = new ArrayList<>();
        for (var e : counts.entrySet()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("status", e.getKey().name());
            m.put("label", e.getKey().name().replace('_', ' '));
            m.put("count", e.getValue());
            distribution.add(m);
        }
        out.put("statusDistribution", distribution);

        Map<String, Integer> gap = new LinkedHashMap<>();
        for (MatchResult mr : matchResults.findByCandidateIdOrderByCreatedAtDesc(candidateId)) {
            if (mr.missingSkills == null) continue;
            for (Map<String, Object> s : mr.missingSkills) {
                String name = String.valueOf(s.get("name"));
                gap.merge(name, 1, Integer::sum);
            }
        }
        List<Map<String, Object>> skillGap = gap.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(8)
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("skill", e.getKey());
                    m.put("count", e.getValue());
                    return m;
                }).toList();
        out.put("skillGap", skillGap);

        out.put("recommendedJobs", recommendations.recommend(candidateId));

        List<Map<String, Object>> trend = dailyTrend(mine);
        out.put("applicationTrend", trend);

        out.put("recentActivity", notifications.list(candidateId, 0, 8).content());
        out.put("unreadNotifications", notifications.unreadCount(candidateId));

        List<Map<String, Object>> upcoming = interviews.findByCandidate(candidateId).stream()
                .filter(i -> "SCHEDULED".equals(i.status) && i.scheduledAt.isAfter(Instant.now().minusSeconds(3600)))
                .limit(5).map(interviewService::dto).toList();
        out.put("upcomingInterviews", upcoming);
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> recruiterDashboard(UUID recruiterId) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("activeJobs", jobs.countByRecruiterIdAndStatus(recruiterId, "PUBLISHED"));
        out.put("totalJobs", jobs.countByRecruiterId(recruiterId));
        out.put("totalApplications", applications.countForRecruiter(recruiterId));

        List<Map<String, Object>> funnel = new ArrayList<>();
        Map<String, Long> funnelMap = new LinkedHashMap<>();
        for (Object[] row : applications.statusFunnelForRecruiter(recruiterId)) {
            funnelMap.put(((ApplicationStatus) row[0]).name(), ((Number) row[1]).longValue());
        }
        for (ApplicationStatus s : List.of(ApplicationStatus.APPLIED, ApplicationStatus.UNDER_REVIEW,
                ApplicationStatus.SHORTLISTED, ApplicationStatus.INTERVIEW_SCHEDULED,
                ApplicationStatus.INTERVIEW_COMPLETED, ApplicationStatus.OFFERED, ApplicationStatus.REJECTED)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("status", s.name());
            m.put("label", s.name().replace('_', ' '));
            m.put("count", funnelMap.getOrDefault(s.name(), 0L));
            funnel.add(m);
        }
        out.put("funnel", funnel);

        out.put("applicationTrend", dailyTrend(applications.findRecentForRecruiter(recruiterId, Instant.now().minusSeconds(30L * 86400))));

        List<Map<String, Object>> skills = new ArrayList<>();
        for (Object[] row : jobSkills.skillDistribution(recruiterId)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("skill", row[0]);
            m.put("jobs", ((Number) row[1]).longValue());
            skills.add(m);
        }
        out.put("skillDistribution", skills.stream().limit(10).toList());

        List<Map<String, Object>> upcoming = interviews.findByRecruiter(recruiterId).stream()
                .filter(i -> "SCHEDULED".equals(i.status) && i.scheduledAt.isAfter(Instant.now().minusSeconds(3600)))
                .limit(5).map(interviewService::dto).toList();
        out.put("upcomingInterviews", upcoming);

        List<Map<String, Object>> recent = applications.findRecentByRecruiter(recruiterId, PageRequest.of(0, 8)).stream()
                .map(a -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("applicationId", a.id);
                    m.put("candidateName", a.candidate.fullName);
                    m.put("jobTitle", a.job.title);
                    m.put("status", a.status);
                    m.put("matchScore", a.matchScore);
                    m.put("createdAt", a.createdAt);
                    return m;
                }).toList();
        out.put("recentActivity", recent);
        return out;
    }

    private List<Map<String, Object>> dailyTrend(List<Application> apps) {
        Map<LocalDate, Long> byDay = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (int i = 29; i >= 0; i--) byDay.put(today.minusDays(i), 0L);
        for (Application a : apps) {
            if (a.createdAt == null) continue;
            LocalDate d = a.createdAt.atZone(ZoneOffset.UTC).toLocalDate();
            if (byDay.containsKey(d)) byDay.merge(d, 1L, Long::sum);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (var e : byDay.entrySet()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("date", e.getKey().toString());
            m.put("count", e.getValue());
            out.add(m);
        }
        return out;
    }
}

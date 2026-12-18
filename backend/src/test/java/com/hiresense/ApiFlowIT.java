package com.hiresense;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiresense.user.Role;
import com.hiresense.user.RoleRepository;
import com.hiresense.user.User;
import com.hiresense.user.UserRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ApiFlowIT {
    @Autowired TestRestTemplate rest;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder encoder;

    static String candidateToken, candidate2Token, recruiterToken, recruiter2Token, adminToken;
    static String candidateRefresh, candidateId;
    static String jobId, applicationId, resumeId, interviewId, sessionId;

    @BeforeEach
    void setupTokens() {
        if (candidateToken != null) return;
        // Seed an admin account (not exposed through public registration).
        User admin = new User();
        admin.email = "admin@test.dev";
        admin.fullName = "Test Admin";
        admin.passwordHash = encoder.encode("AdminPass123");
        admin.roles.add(roles.findByName("ADMIN").orElseThrow(() -> new IllegalStateException("roles not seeded")));
        users.save(admin);

        Map<String, Object> c1 = register("Ada Candidate", "ada@test.dev", "Password123", "CANDIDATE");
        candidateToken = (String) c1.get("accessToken");
        candidateRefresh = (String) c1.get("refreshToken");
        candidateId = (String) ((Map<?, ?>) c1.get("user")).get("id");
        candidate2Token = (String) register("Eve Other", "eve@test.dev", "Password123", "CANDIDATE").get("accessToken");
        recruiterToken = (String) register("Rita Recruiter", "rita@test.dev", "Password123", "RECRUITER").get("accessToken");
        recruiter2Token = (String) register("Rob Other", "rob@test.dev", "Password123", "RECRUITER").get("accessToken");
        adminToken = (String) login("admin@test.dev", "AdminPass123").get("accessToken");
    }

    // ------------------------------------------------------------------ auth

    @Test @Order(1)
    void registrationValidationAndDuplicateEmailAreRejected() {
        assertThat(post("/api/v1/auth/register", null, Map.of("fullName", "X", "email", "bad", "password", "short", "role", "CANDIDATE")).getStatusCode().value()).isEqualTo(400);
        assertThat(post("/api/v1/auth/register", null, Map.of("fullName", "X", "email", "x@test.dev", "password", "Password123", "role", "ADMIN")).getStatusCode().value()).isEqualTo(400);
        assertThat(post("/api/v1/auth/register", null, Map.of("fullName", "Ada", "email", "ada@test.dev", "password", "Password123", "role", "CANDIDATE")).getStatusCode().value()).isEqualTo(409);
        assertThat(post("/api/v1/auth/login", null, Map.of("email", "ada@test.dev", "password", "WrongPass1")).getStatusCode().value()).isEqualTo(401);
        assertThat(get("/api/v1/auth/me", candidateToken).getBody().path("data").path("email").asText()).isEqualTo("ada@test.dev");
        assertThat(get("/api/v1/auth/me", null).getStatusCode().value()).isEqualTo(401);
    }

    @Test @Order(2)
    void refreshTokensRotateAndReuseRevokesFamily() {
        Map<String, Object> login = login("ada@test.dev", "Password123");
        String r1 = (String) login.get("refreshToken");
        ResponseEntity<JsonNode> rotated = post("/api/v1/auth/refresh", null, Map.of("refreshToken", r1));
        assertThat(rotated.getStatusCode().value()).isEqualTo(200);
        String r2 = rotated.getBody().path("data").path("refreshToken").asText();
        assertThat(r2).isNotEqualTo(r1);
        // Reusing the rotated token is treated as theft.
        assertThat(post("/api/v1/auth/refresh", null, Map.of("refreshToken", r1)).getStatusCode().value()).isEqualTo(401);
        // The whole family is now revoked, including r2.
        assertThat(post("/api/v1/auth/refresh", null, Map.of("refreshToken", r2)).getStatusCode().value()).isEqualTo(401);
        // Fresh login still works.
        assertThat(login("ada@test.dev", "Password123")).containsKey("accessToken");
    }

    // ------------------------------------------------------------------ jobs

    @Test @Order(3)
    void recruiterCreatesAndPublishesJobAndRoleGuardsHold() {
        Map<String, Object> job = new LinkedHashMap<>();
        job.put("title", "Backend Engineer (Java)");
        job.put("company", "Acme Cloud");
        job.put("description", "Design and build REST APIs with Java 21 and Spring Boot. Model data in PostgreSQL, write automated tests and ship services with Docker. You will review code and own services in production.");
        job.put("responsibilities", "Build APIs, review code, monitor production");
        job.put("location", "Berlin");
        job.put("remote", true);
        job.put("employmentType", "FULL_TIME");
        job.put("experienceLevel", "MID");
        job.put("minSalary", 60000);
        job.put("maxSalary", 85000);
        job.put("currency", "EUR");
        job.put("skills", List.of(
                Map.of("name", "Java", "weight", 3.0, "required", true),
                Map.of("name", "Spring Boot", "weight", 3.0, "required", true),
                Map.of("name", "PostgreSQL", "weight", 2.0, "required", true),
                Map.of("name", "Docker", "weight", 1.0, "required", false),
                Map.of("name", "Kubernetes", "weight", 1.0, "required", false)));

        assertThat(post("/api/v1/jobs", candidateToken, job).getStatusCode().value()).isEqualTo(403);
        ResponseEntity<JsonNode> created = post("/api/v1/jobs", recruiterToken, job);
        assertThat(created.getStatusCode().value()).isEqualTo(201);
        jobId = created.getBody().path("data").path("id").asText();
        assertThat(created.getBody().path("data").path("status").asText()).isEqualTo("DRAFT");

        // Draft is hidden from the public listing.
        assertThat(get("/api/v1/jobs", null).getBody().path("data").path("totalElements").asLong()).isZero();
        // Another recruiter cannot publish it.
        assertThat(post("/api/v1/jobs/" + jobId + "/publish", recruiter2Token, null).getStatusCode().value()).isEqualTo(403);
        ResponseEntity<JsonNode> published = post("/api/v1/jobs/" + jobId + "/publish", recruiterToken, null);
        assertThat(published.getStatusCode().value()).isEqualTo(200);
        assertThat(published.getBody().path("data").path("status").asText()).isEqualTo("PUBLISHED");

        ResponseEntity<JsonNode> listing = get("/api/v1/jobs?q=backend&remote=true", null);
        assertThat(listing.getBody().path("data").path("totalElements").asLong()).isEqualTo(1);
        assertThat(get("/api/v1/jobs/" + jobId, null).getBody().path("data").path("skills")).hasSize(5);

        // Invalid payload (too short description) fails validation.
        Map<String, Object> bad = new LinkedHashMap<>(job);
        bad.put("description", "too short");
        assertThat(post("/api/v1/jobs", recruiterToken, bad).getStatusCode().value()).isEqualTo(400);
    }

    // ----------------------------------------------------------------- resume

    @Test @Order(4)
    void resumeUploadValidatesFileTypeConsentAndSize() throws Exception {
        byte[] pdf = samplePdf();
        assertThat(upload(candidateToken, "resume.pdf", pdf, false).getStatusCode().value()).isEqualTo(400);
        assertThat(upload(candidateToken, "resume.txt", "plain text".getBytes(), true).getStatusCode().value()).isEqualTo(400);
        assertThat(upload(candidateToken, "resume.pdf", "not really a pdf".getBytes(), true).getStatusCode().value()).isEqualTo(400);
        assertThat(upload(candidateToken, "resume.pdf", "%PDF-garbage".getBytes(), true).getStatusCode().value()).isEqualTo(400);

        ResponseEntity<JsonNode> ok = upload(candidateToken, "resume.pdf", pdf, true);
        assertThat(ok.getStatusCode().value()).isEqualTo(201);
        JsonNode data = ok.getBody().path("data");
        resumeId = data.path("id").asText();
        assertThat(data.path("parsedData").path("engine").asText()).isEqualTo("fallback");
        assertThat(data.path("parsedData").path("skills").toString()).contains("Java");
        assertThat(data.path("latestAnalysis").path("atsScore").asInt()).isBetween(0, 100);
        assertThat(data.path("latestAnalysis").path("recommendations")).isNotEmpty();
        assertThat(data.path("latestAnalysis").path("engine").asText()).isEqualTo("fallback");

        // Ownership: another candidate cannot read or delete it.
        assertThat(get("/api/v1/resumes/" + resumeId, candidate2Token).getStatusCode().value()).isEqualTo(404);
        assertThat(delete("/api/v1/resumes/" + resumeId, candidate2Token).getStatusCode().value()).isEqualTo(404);
        assertThat(get("/api/v1/resumes/" + resumeId + "/download", candidate2Token).getStatusCode().value()).isEqualTo(404);

        // Candidate skills were extracted from the resume.
        JsonNode skills = get("/api/v1/candidates/me/skills", candidateToken).getBody().path("data");
        List<String> names = new ArrayList<>();
        skills.forEach(s -> names.add(s.path("name").asText()));
        assertThat(names).contains("Java", "Spring Boot", "PostgreSQL");

        // Analyze against the job falls back gracefully with AI down.
        ResponseEntity<JsonNode> analysis = post("/api/v1/resumes/" + resumeId + "/analyze?jobId=" + jobId, candidateToken, null);
        assertThat(analysis.getStatusCode().value()).isEqualTo(200);
        assertThat(analysis.getBody().path("data").path("breakdown").has("skill_alignment")).isTrue();
    }

    // ----------------------------------------------------------- application

    @Test @Order(5)
    void applicationLifecycleWithExplainableMatchingAndAccessControl() {
        // Recruiters cannot apply; candidates cannot use recruiter APIs.
        assertThat(post("/api/v1/applications", recruiterToken, Map.of("jobId", jobId, "resumeId", resumeId)).getStatusCode().value()).isEqualTo(403);

        ResponseEntity<JsonNode> applied = post("/api/v1/applications", candidateToken,
                Map.of("jobId", jobId, "resumeId", resumeId, "coverLetter", "I build reliable Java services."));
        assertThat(applied.getStatusCode().value()).isEqualTo(201);
        JsonNode app = applied.getBody().path("data");
        applicationId = app.path("id").asText();
        assertThat(app.path("status").asText()).isEqualTo("APPLIED");
        assertThat(app.path("matchScore").asDouble()).isGreaterThan(50.0);

        // Duplicate application is rejected.
        assertThat(post("/api/v1/applications", candidateToken, Map.of("jobId", jobId, "resumeId", resumeId)).getStatusCode().value()).isEqualTo(409);

        // Recruiter sees the application with match explanations.
        ResponseEntity<JsonNode> list = get("/api/v1/recruiter/jobs/" + jobId + "/applications?skill=Java", recruiterToken);
        assertThat(list.getStatusCode().value()).isEqualTo(200);
        assertThat(list.getBody().path("data").path("totalElements").asLong()).isEqualTo(1);
        JsonNode row = list.getBody().path("data").path("content").get(0);
        assertThat(row.path("matchedSkills").toString()).contains("Java");
        assertThat(row.path("missingSkills").toString()).contains("Kubernetes");
        assertThat(get("/api/v1/recruiter/jobs/" + jobId + "/applications?skill=Kubernetes", recruiterToken)
                .getBody().path("data").path("totalElements").asLong()).isZero();

        // Other recruiters and other candidates are blocked.
        assertThat(get("/api/v1/recruiter/jobs/" + jobId + "/applications", recruiter2Token).getStatusCode().value()).isEqualTo(403);
        assertThat(get("/api/v1/recruiter/applications/" + applicationId, recruiter2Token).getStatusCode().value()).isEqualTo(404);
        assertThat(get("/api/v1/applications/" + applicationId, candidate2Token).getStatusCode().value()).isEqualTo(404);
        assertThat(patch("/api/v1/recruiter/applications/" + applicationId + "/status", recruiter2Token, Map.of("status", "UNDER_REVIEW")).getStatusCode().value()).isEqualTo(403);

        ResponseEntity<JsonNode> detail = get("/api/v1/recruiter/applications/" + applicationId, recruiterToken);
        JsonNode match = detail.getBody().path("data").path("match");
        assertThat(match.path("engine").asText()).isEqualTo("fallback-tfidf");
        assertThat(match.path("explanation").path("needs_manual_review")).isNotEmpty();
        assertThat(match.path("needsReview").asBoolean()).isTrue();
        assertThat(match.path("overallScore").asDouble()).isBetween(0.0, 100.0);
        assertThat(detail.getBody().path("data").path("allowedNextStatuses").toString()).contains("UNDER_REVIEW");

        // Illegal jump APPLIED -> OFFERED is rejected.
        assertThat(patch("/api/v1/recruiter/applications/" + applicationId + "/status", recruiterToken, Map.of("status", "OFFERED")).getStatusCode().value()).isEqualTo(400);

        assertThat(patch("/api/v1/recruiter/applications/" + applicationId + "/status", recruiterToken, Map.of("status", "UNDER_REVIEW", "note", "Looks relevant")).getStatusCode().value()).isEqualTo(200);
        assertThat(patch("/api/v1/recruiter/applications/" + applicationId + "/status", recruiterToken, Map.of("status", "SHORTLISTED")).getStatusCode().value()).isEqualTo(200);

        // Schedule interview -> INTERVIEW_SCHEDULED
        Map<String, Object> schedule = new LinkedHashMap<>();
        schedule.put("scheduledAt", Instant.now().plus(2, ChronoUnit.DAYS).toString());
        schedule.put("durationMinutes", 60);
        schedule.put("mode", "VIDEO");
        schedule.put("locationOrLink", "https://meet.example.com/abc");
        schedule.put("notes", "System design focus");
        ResponseEntity<JsonNode> interview = post("/api/v1/recruiter/applications/" + applicationId + "/interviews", recruiterToken, schedule);
        assertThat(interview.getStatusCode().value()).isEqualTo(200);
        interviewId = interview.getBody().path("data").path("id").asText();
        assertThat(get("/api/v1/applications/" + applicationId, candidateToken).getBody().path("data").path("status").asText())
                .isEqualTo("INTERVIEW_SCHEDULED");

        // Candidate sees the interview; the other recruiter cannot complete it.
        assertThat(get("/api/v1/interviews", candidateToken).getBody().path("data")).hasSize(1);
        assertThat(post("/api/v1/recruiter/interviews/" + interviewId + "/complete", recruiter2Token, null).getStatusCode().value()).isEqualTo(403);
        assertThat(post("/api/v1/recruiter/interviews/" + interviewId + "/complete", recruiterToken, null).getStatusCode().value()).isEqualTo(200);
        assertThat(get("/api/v1/applications/" + applicationId, candidateToken).getBody().path("data").path("status").asText())
                .isEqualTo("INTERVIEW_COMPLETED");

        // Invalid interview time in the past is rejected.
        Map<String, Object> past = new LinkedHashMap<>(schedule);
        past.put("scheduledAt", Instant.now().minus(2, ChronoUnit.HOURS).toString());
        assertThat(post("/api/v1/recruiter/applications/" + applicationId + "/interviews", recruiterToken, past).getStatusCode().value()).isEqualTo(400);

        ResponseEntity<JsonNode> offered = patch("/api/v1/recruiter/applications/" + applicationId + "/status", recruiterToken, Map.of("status", "OFFERED", "note", "Strong interview"));
        assertThat(offered.getBody().path("data").path("status").asText()).isEqualTo("OFFERED");
        JsonNode history = get("/api/v1/applications/" + applicationId, candidateToken).getBody().path("data").path("history");
        assertThat(history.size()).isGreaterThanOrEqualTo(6);
        assertThat(history.get(history.size() - 1).path("toStatus").asText()).isEqualTo("OFFERED");

        // Rematch works and is owner-only.
        assertThat(post("/api/v1/recruiter/applications/" + applicationId + "/rematch", recruiter2Token, null).getStatusCode().value()).isEqualTo(403);
        ResponseEntity<JsonNode> rematch = post("/api/v1/recruiter/applications/" + applicationId + "/rematch", recruiterToken, null);
        assertThat(rematch.getStatusCode().value()).isEqualTo(200);
        assertThat(rematch.getBody().path("data").path("matchedSkills")).isNotEmpty();
    }

    @Test @Order(6)
    void withdrawAndResumeDeletionWork() throws Exception {
        // Create a second job and withdraw the application in APPLIED state.
        Map<String, Object> job = new LinkedHashMap<>();
        job.put("title", "Platform Engineer");
        job.put("company", "Acme Cloud");
        job.put("description", "Operate Kubernetes clusters and build CI/CD pipelines with Docker on AWS. Strong Linux skills required for this platform role.");
        job.put("skills", List.of(Map.of("name", "Docker", "weight", 2.0), Map.of("name", "Linux", "weight", 2.0)));
        ResponseEntity<JsonNode> created = post("/api/v1/jobs", recruiterToken, job);
        String secondJob = created.getBody().path("data").path("id").asText();
        post("/api/v1/jobs/" + secondJob + "/publish", recruiterToken, null);

        ResponseEntity<JsonNode> applied = post("/api/v1/applications", candidateToken, Map.of("jobId", secondJob, "resumeId", resumeId));
        assertThat(applied.getStatusCode().value()).isEqualTo(201);
        String withdrawId = applied.getBody().path("data").path("id").asText();
        assertThat(post("/api/v1/applications/" + withdrawId + "/withdraw", candidateToken, Map.of("note", "Took another offer")).getStatusCode().value()).isEqualTo(200);
        // Recruiters cannot force WITHDRAWN through the status endpoint.
        assertThat(patch("/api/v1/recruiter/applications/" + withdrawId + "/status", recruiterToken, Map.of("status", "WITHDRAWN")).getStatusCode().value()).isEqualTo(400);
        // Terminal state: cannot be reviewed afterwards.
        assertThat(patch("/api/v1/recruiter/applications/" + withdrawId + "/status", recruiterToken, Map.of("status", "UNDER_REVIEW")).getStatusCode().value()).isEqualTo(400);

        // Resume deletion (candidate right to erase). Upload a second copy for the main flow.
        ResponseEntity<JsonNode> extra = upload(candidateToken, "old-resume.pdf", samplePdf(), true);
        String extraId = extra.getBody().path("data").path("id").asText();
        assertThat(delete("/api/v1/resumes/" + extraId, candidateToken).getStatusCode().value()).isEqualTo(200);
        assertThat(get("/api/v1/resumes/" + extraId, candidateToken).getStatusCode().value()).isEqualTo(404);
    }

    @Test @Order(7)
    void dashboardsSkillGapAndInterviewPrepUseFallbacksWhenAiIsDown() {
        ResponseEntity<JsonNode> cDash = get("/api/v1/dashboard/candidate", candidateToken);
        assertThat(cDash.getStatusCode().value()).isEqualTo(200);
        assertThat(cDash.getBody().path("data").path("resumeScore").asInt()).isBetween(0, 100);
        assertThat(cDash.getBody().path("data").path("totalApplications").asInt()).isEqualTo(2);
        assertThat(cDash.getBody().path("data").path("statusDistribution")).isNotEmpty();
        assertThat(get("/api/v1/candidates/me/recommended-jobs", candidate2Token).getBody().path("data")).isNotEmpty();
        assertThat(cDash.getBody().path("data").path("applicationTrend")).hasSize(30);

        ResponseEntity<JsonNode> rDash = get("/api/v1/dashboard/recruiter", recruiterToken);
        assertThat(rDash.getStatusCode().value()).isEqualTo(200);
        assertThat(rDash.getBody().path("data").path("activeJobs").asInt()).isEqualTo(2);
        assertThat(rDash.getBody().path("data").path("funnel")).hasSize(7);
        assertThat(rDash.getBody().path("data").path("skillDistribution")).isNotEmpty();
        assertThat(get("/api/v1/dashboard/candidate", recruiterToken).getStatusCode().value()).isEqualTo(403);

        ResponseEntity<JsonNode> gap = get("/api/v1/interview-prep/skill-gap?jobId=" + jobId, candidateToken);
        assertThat(gap.getStatusCode().value()).isEqualTo(200);
        assertThat(gap.getBody().path("data").path("engine").asText()).isEqualTo("fallback");
        assertThat(gap.getBody().path("data").path("missingSkills").toString()).contains("Kubernetes");
        assertThat(gap.getBody().path("data").path("roadmap")).isNotEmpty();
        assertThat(gap.getBody().path("data").path("projects")).isNotEmpty();

        ResponseEntity<JsonNode> prep = post("/api/v1/interview-prep/generate", candidateToken, Map.of("jobId", jobId));
        assertThat(prep.getStatusCode().value()).isEqualTo(200);
        JsonNode data = prep.getBody().path("data");
        assertThat(data.path("provider").asText()).isEqualTo("template");
        assertThat(data.path("questions").size()).isGreaterThanOrEqualTo(10);
        sessionId = data.path("sessionId").asText();
        List<String> categories = new ArrayList<>();
        data.path("questions").forEach(q -> categories.add(q.path("category").asText()));
        assertThat(categories).contains("TECHNICAL", "DSA", "PROJECT", "BEHAVIORAL");
        data.path("questions").forEach(q -> {
            assertThat(q.path("question").asText()).isNotBlank();
            assertThat(q.path("suggestedAnswer").asText()).isNotBlank();
        });
        assertThat(get("/api/v1/interview-prep/history", candidateToken).getBody().path("data")).isNotEmpty();
        assertThat(patch("/api/v1/interview-prep/sessions/" + sessionId, candidateToken, Map.of("selfRating", 4, "notes", "DSA answers felt clear")).getStatusCode().value()).isEqualTo(200);
        assertThat(patch("/api/v1/interview-prep/sessions/" + sessionId, candidate2Token, Map.of("selfRating", 1)).getStatusCode().value()).isEqualTo(404);

        // Match preview without applying.
        ResponseEntity<JsonNode> preview = get("/api/v1/jobs/" + jobId + "/match-preview", candidateToken);
        assertThat(preview.getStatusCode().value()).isEqualTo(200);
        assertThat(preview.getBody().path("data").path("explanation").path("summary").asText()).isNotBlank();

        // Notifications exist for candidate and recruiter.
        assertThat(get("/api/v1/notifications", candidateToken).getBody().path("data").path("content")).isNotEmpty();
        assertThat(get("/api/v1/notifications/unread-count", recruiterToken).getBody().path("data").path("count").asInt()).isGreaterThan(0);
    }

    // ------------------------------------------------------------------ admin

    @Test @Order(8)
    void adminManagesUsersAuditLogsReportsAndHealth() {
        assertThat(get("/api/v1/admin/users", candidateToken).getStatusCode().value()).isEqualTo(403);
        assertThat(get("/api/v1/admin/users", recruiterToken).getStatusCode().value()).isEqualTo(403);

        ResponseEntity<JsonNode> list = get("/api/v1/admin/users?role=CANDIDATE&q=ada", adminToken);
        assertThat(list.getStatusCode().value()).isEqualTo(200);
        assertThat(list.getBody().path("data").path("totalElements").asLong()).isEqualTo(1);
        String adaId = list.getBody().path("data").path("content").get(0).path("id").asText();

        // Disable, verify login is blocked and refresh tokens are revoked, then re-enable.
        assertThat(patch("/api/v1/admin/users/" + adaId + "/status", adminToken, Map.of("enabled", false)).getStatusCode().value()).isEqualTo(200);
        assertThat(post("/api/v1/auth/login", null, Map.of("email", "ada@test.dev", "password", "Password123")).getStatusCode().value()).isEqualTo(403);
        assertThat(post("/api/v1/auth/refresh", null, Map.of("refreshToken", candidateRefresh)).getStatusCode().value()).isEqualTo(401);
        assertThat(patch("/api/v1/admin/users/" + adaId + "/status", adminToken, Map.of("enabled", true)).getStatusCode().value()).isEqualTo(200);
        assertThat(login("ada@test.dev", "Password123")).containsKey("accessToken");

        // Role guardrails.
        assertThat(patch("/api/v1/admin/users/" + adaId + "/roles", adminToken, Map.of("roles", List.of("RECRUITER"))).getStatusCode().value()).isEqualTo(200);
        assertThat(patch("/api/v1/admin/users/" + adaId + "/roles", adminToken, Map.of("roles", List.of("CANDIDATE"))).getStatusCode().value()).isEqualTo(200);
        assertThat(patch("/api/v1/admin/users/" + adaId + "/roles", adminToken, Map.of("roles", List.of("SUPERUSER"))).getStatusCode().value()).isEqualTo(400);

        // Audit trail is recorded.
        ResponseEntity<JsonNode> logs = get("/api/v1/admin/audit-logs?action=APPLICATION_STATUS_CHANGED", adminToken);
        assertThat(logs.getStatusCode().value()).isEqualTo(200);
        assertThat(logs.getBody().path("data").path("totalElements").asLong()).isGreaterThan(0);
        assertThat(logs.getBody().path("data").path("content").get(0).path("correlationId").asText()).isNotBlank();

        // Report flow.
        ResponseEntity<JsonNode> report = post("/api/v1/reports", candidateToken, Map.of("jobId", jobId, "reason", "Misleading salary", "details", "Salary differs from the call."));
        assertThat(report.getStatusCode().value()).isEqualTo(201);
        String reportId = report.getBody().path("data").path("id").asText();
        assertThat(get("/api/v1/admin/reports?status=OPEN", adminToken).getBody().path("data").path("totalElements").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(patch("/api/v1/admin/reports/" + reportId, adminToken, Map.of("status", "ACTIONED")).getStatusCode().value()).isEqualTo(200);

        ResponseEntity<JsonNode> health = get("/api/v1/admin/health", adminToken);
        assertThat(health.getBody().path("data").path("database").asText()).isEqualTo("UP");
        assertThat(health.getBody().path("data").path("aiService").asText()).isEqualTo("DOWN");
        assertThat(health.getBody().path("data").path("counts").path("users").asLong()).isGreaterThanOrEqualTo(5);
    }

    @Test @Order(9)
    void publicHealthEndpointAndCorrelationIdArePresent() {
        ResponseEntity<JsonNode> health = rest.getForEntity("/actuator/health", JsonNode.class);
        assertThat(health.getStatusCode().value()).isEqualTo(200);
        assertThat(health.getBody().path("status").asText()).isEqualTo("UP");
        assertThat(health.getHeaders().getFirst("X-Correlation-Id")).isNotBlank();
        assertThat(get("/api/v1/does-not-exist", candidateToken).getStatusCode().value()).isEqualTo(404);
    }

    // --------------------------------------------------------------- helpers

    private Map<String, Object> register(String name, String email, String password, String role) {
        ResponseEntity<JsonNode> res = post("/api/v1/auth/register", null,
                Map.of("fullName", name, "email", email, "password", password, "role", role));
        assertThat(res.getStatusCode().value()).as(res.getBody().toString()).isEqualTo(201);
        return mapper.convertValue(res.getBody().path("data"), Map.class);
    }

    private Map<String, Object> login(String email, String password) {
        ResponseEntity<JsonNode> res = post("/api/v1/auth/login", null, Map.of("email", email, "password", password));
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        return mapper.convertValue(res.getBody().path("data"), Map.class);
    }

    private HttpHeaders headers(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) h.setBearerAuth(token);
        return h;
    }

    private ResponseEntity<JsonNode> get(String path, String token) {
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers(token)), JsonNode.class);
    }

    private ResponseEntity<JsonNode> post(String path, String token, Object body) {
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers(token)), JsonNode.class);
    }

    private ResponseEntity<JsonNode> patch(String path, String token, Object body) {
        return rest.exchange(path, HttpMethod.PATCH, new HttpEntity<>(body, headers(token)), JsonNode.class);
    }

    private ResponseEntity<JsonNode> delete(String path, String token) {
        return rest.exchange(path, HttpMethod.DELETE, new HttpEntity<>(headers(token)), JsonNode.class);
    }

    private ResponseEntity<JsonNode> upload(String token, String filename, byte[] content, boolean consent) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.MULTIPART_FORM_DATA);
        h.setBearerAuth(token);
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(content) {
            @Override public String getFilename() { return filename; }
        });
        body.add("consent", String.valueOf(consent));
        return rest.exchange("/api/v1/resumes", HttpMethod.POST, new HttpEntity<>(body, h), JsonNode.class);
    }

    static byte[] samplePdf() throws Exception {
        String text = """
                Ada Candidate
                ada@test.dev | github.com/ada

                SUMMARY
                Backend engineer who builds reliable services with Java and Spring Boot.

                SKILLS
                Java, Spring Boot, PostgreSQL, REST APIs, Docker, Testing

                EXPERIENCE
                Backend Engineer, Northwind
                - Built REST APIs in Java and Spring Boot for billing
                - Designed PostgreSQL schemas and reduced query time by 35 percent

                PROJECTS
                Ledger Service
                Double-entry ledger API built with Java, Spring Boot and PostgreSQL.

                EDUCATION
                BSc Computer Science, Example University

                CERTIFICATIONS
                AWS Certified Developer
                """;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                cs.newLineAtOffset(40, 750);
                for (String line : text.split("\n")) {
                    cs.showText(line.replaceAll("[^\\x20-\\x7E]", ""));
                    cs.newLineAtOffset(0, -12);
                }
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}

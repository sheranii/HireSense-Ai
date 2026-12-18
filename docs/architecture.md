# Architecture

## System context

HireSense AI has three deployable services and one PostgreSQL database:

| Service | Stack | Responsibility |
| --- | --- | --- |
| `frontend/` | React 18, TypeScript, Vite, Tailwind, hand-written shadcn-style UI | Candidate, recruiter and admin workspaces. No secrets in the bundle. |
| `backend/` | Java 21, Spring Boot 3.3, Spring Security, Spring Data JPA, Flyway | Auth, authorization, domain rules, resume storage, audit log, orchestration of the AI service with deterministic fallbacks. |
| `ai-service/` | Python 3.12, FastAPI, spaCy, scikit-learn | Resume parsing, ATS analysis, hybrid matching, skill gap, interview question generation. Stateless. |
| `postgres` | PostgreSQL 16 | Single source of truth. Schema managed by Flyway. |

```mermaid
flowchart LR
    subgraph Browser
        UI[React SPA]
    end

    subgraph Edge
        NGINX[nginx reverse proxy<br/>serves SPA and proxies /api]
    end

    subgraph Backend["Spring Boot API (port 8080)"]
        SEC[Security filter chain<br/>JWT + rate limit + correlation id]
        CTRL[REST controllers /api/v1]
        SVC[Domain services<br/>auth, resume, job, application,<br/>matching, interview, analytics, admin]
        FB[Deterministic fallbacks<br/>ResumeFallback, localMatch,<br/>templateQuestions, skill gap]
        JOBS[DAOs / Spring Data JPA]
        FS[(Resume file storage)]
    end

    subgraph AI["FastAPI AI service (port 8000)"]
        PARSE[Resume parser]
        ATS[ATS analyzer]
        MATCH[Hybrid matcher<br/>skills + TF-IDF + spaCy similarity]
        PREP[Interview prep + skill gap]
    end

    DB[(PostgreSQL 16)]
    LLM[Optional OpenAI-compatible API]

    UI --> NGINX
    NGINX -->|/api/v1, /actuator| SEC --> CTRL --> SVC
    SVC --> FB
    SVC --> JOBS --> DB
    SVC --> FS
    SVC -->|HTTP JSON, timeout| AI
    PREP -. optional, template is default .-> LLM
```

## Key request flows

### Resume upload and analysis

1. Candidate uploads a PDF or DOCX with `consent=true`.
2. Backend validates the file type and size (max 5 MB by default), checks consent, stores the file under `STORAGE_PATH`, extracts plain text with PDFBox or Apache POI, and calls `POST /api/v1/resume/parse` and `POST /api/v1/resume/analyze` on the AI service.
3. If the AI service is down or times out (20 s default, 3 s connect), `ResumeFallback` builds the same response shape from the extracted text. The analysis records its `engine` (`ai-service` or `fallback`).
4. Skills detected in the resume are merged into `candidate_skills` with `source=RESUME` (a manual entry is never downgraded).

### Apply and match

1. Candidate applies with one of their resumes. Backend enforces: job is `PUBLISHED`, resume belongs to the candidate, one application per candidate per job.
2. `MatchingService` builds a payload from job text, job skills (name, aliases, weight, required), candidate skills and parsed projects, then calls the AI matcher.
3. On any failure it uses `localMatch`: weighted skill overlap plus TF-IDF cosine similarity, computed in Java.
4. The `match_results` row stores scores, matched and missing skills, the explanation JSON and `needs_review=true`. Scores are always decision support.

### Recruitment stage machine

```
APPLIED -> UNDER_REVIEW -> SHORTLISTED -> INTERVIEW_SCHEDULED -> INTERVIEW_COMPLETED -> OFFERED
   |            |              |                 |                      |
   +------------+--------------+-----------------+----------------------+--> REJECTED
   |            |
   +------------+--> WITHDRAWN (candidate only, only in APPLIED / UNDER_REVIEW)
```

- Only the recruiter who owns the job can change the stage. Administrators can manage interviews.
- Every transition is validated by `ApplicationService.TRANSITIONS`, written to `application_status_history`, audited, and notified to the candidate.

## Frontend structure

```
frontend/src
  lib/            api client (token store, auto-refresh, errors), types, utils
  context/        AuthContext, ThemeContext
  components/     ui primitives (button, card, badge, form, feedback, toast)
                  shared.tsx (PageHeader, ScoreRing, MatchExplanation, ...)
                  layout/AppShell.tsx (role sidebar, notifications, theme, account)
  pages/
    Landing, Login, Register, Notifications, NotFound
    candidate/    Dashboard, Resumes, ResumeDetail, Jobs, JobDetail,
                  Applications, ApplicationDetail, InterviewPrep, Profile
    recruiter/    Dashboard, Jobs, JobEditor, JobApplicants,
                  ApplicationReview, Interviews, Profile
    admin/        Overview, Users, Reports, AuditLogs
```

- Access tokens live in memory-like `localStorage` keys and refresh tokens are rotated by the backend. A 401 triggers a single refresh attempt, then the request is retried once.
- Role routes are guarded by `ProtectedRoute`. The sidebar shows only the routes for the signed-in role.
- Theming uses CSS variables with a `.dark` class; dark is the default.

## Data model

See the ER diagram in the [README](../README.md#data-model). Schema source: `backend/src/main/resources/db/migration/V1__init.sql` and `V2__seed_roles_skills.sql`.

## Failure behaviour

| Failure | Behaviour |
| --- | --- |
| AI service down or slow | Every AI call has timeouts and returns empty. Java/Python deterministic fallbacks keep upload, analysis, matching, skill gap and interview questions working. |
| External LLM down or not configured | AI service uses the built-in template question generator. |
| Refresh token reuse | The whole token family is revoked immediately, the user must sign in again. |
| Database unavailable | API returns 5xx; health endpoint reports DOWN. |

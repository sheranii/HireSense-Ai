# HireSense AI — Intelligent Recruitment and Resume Analysis Platform

**Explainable resume analysis, hybrid job matching and a human-led recruitment workflow.**

[![CI](https://github.com/sheranii/HireSense-Ai/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/sheranii/HireSense-Ai/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3](https://img.shields.io/badge/Spring_Boot-3.3-6DB33F)
![React 18](https://img.shields.io/badge/React-18-61DAFB)
![FastAPI](https://img.shields.io/badge/FastAPI-Python_3.12-009688)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1)

HireSense AI is a full-stack recruitment platform for candidates, recruiters and administrators. Candidates upload resumes with explicit consent, read an ATS compatibility analysis, preview explainable job matches before applying, track their applications, prepare for interviews and follow a skill-gap roadmap. Recruiters publish jobs with weighted skills, review applicants with a transparent match breakdown, move applications through a validated stage machine and schedule interviews. Administrators manage users, roles, reports and audit logs and monitor live service health.

Scores are decision support only. The platform never auto-rejects or auto-hires, does not use protected characteristics, and works fully without a paid AI provider.

No live demo is hosted at the moment. See [Deployment](#deployment) for the hosting analysis and exact blockers.

## Project overview

Recruitment teams receive more resumes than they can read carefully, and candidates rarely learn *why* a role does or does not fit them. Most tools hide the reasoning behind a single opaque score.

HireSense AI addresses both sides with the same explainable pipeline:

- Resume text is extracted from PDF or DOCX, split into sections and mapped to a controlled skill taxonomy.
- An ATS compatibility score is computed from actual resume structure, keywords, readability, formatting and job skill alignment.
- A hybrid matcher combines weighted skill coverage with TF-IDF cosine similarity and stores matched skills, missing skills, evidence and a human-review checklist for every result.
- Every stage change, interview and administrative action is recorded, audited and notified in-app.

## Key features

### Candidates

- Registration, login, refresh-token sessions and profile management with skills
- Resume upload (PDF/DOCX) with explicit consent, file type and size validation, primary resume selection, download and permanent deletion of a resume with its analysis data
- ATS compatibility analysis with a 100-point breakdown, notes and prioritized recommendations
- Job discovery with search, filters, sorting and pagination
- Match preview before applying, with matched and missing skills and an explanation
- Application tracking, withdrawal where allowed and stage history
- Interview preparation with technical, DSA, project and behavioral questions, suggested answers, practice feedback and history; clearly labelled template provider by default, optional OpenAI-compatible provider
- Skill gap analysis with learning path, phased roadmap and practice project ideas
- In-app notifications, light and dark themes

### Recruiters

- Recruiter dashboard with real pipeline, application trend, in-demand skills and upcoming interviews
- Company profile and job creation, editing, publishing, closing and reopening
- Required and preferred skills with configurable weights (0.1–3.0)
- Applicant search by name, email, skill and stage, sorted by match score
- Application review with the match explanation, parsed resume, cover letter, full resume text and stage history
- Manual stage changes with notes, recompute match, interview scheduling, completion and cancellation
- Notifications and activity history; recruiters only see applications for jobs they own

### Administrators

- Live system health, runtime and database counts
- User search, enable/disable accounts and role management (with safeguards against removing the last admin role or disabling yourself)
- Content reports management and filtered audit logs
- Admin routes and APIs protected by role checks; public registration cannot create administrators

### AI service

- PDF/DOCX text extraction and section parsing (handled in the Spring Boot backend with PDFBox and Apache POI)
- Skill extraction over a 38-skill taxonomy with aliases
- ATS analyzer, hybrid TF-IDF + skill matcher, skill gap generator and interview question generator (template engine, optional LLM)
- Prompt-injection detection, contact redaction and input size limits
- Deterministic Java fallbacks on the backend for every AI call, so an AI outage does not break any flow

## Product screenshots

All screenshots were captured from the running stack (PostgreSQL 16 with Flyway migrations, Spring Boot backend, FastAPI AI service and React frontend) with a Playwright script using real browser clicks (`frontend/e2e/capture-screenshots.mjs`) on a fresh database seeded with `SEED_DEMO_DATA=true` and synthetic demo data.

| | |
| --- | --- |
| **Landing page**<br>![Landing page](docs/screenshots/landing.png) | **Candidate dashboard**<br>![Candidate dashboard](docs/screenshots/candidate-dashboard.png) |
| **Resume management with consent-gated upload**<br>![Resumes](docs/screenshots/candidate-resumes.png) | **ATS compatibility analysis**<br>![Resume analysis](docs/screenshots/candidate-resume-analysis.png) |
| **Job detail with explainable match preview**<br>![Job match preview](docs/screenshots/candidate-job-match.png) | **Interview preparation**<br>![Interview preparation](docs/screenshots/candidate-interview-prep.png) |
| **Recruiter dashboard with live pipeline**<br>![Recruiter dashboard](docs/screenshots/recruiter-dashboard.png) | **Recruitment workflow: application review and stage control**<br>![Application review](docs/screenshots/recruiter-application-review.png) |
| **Admin system overview**<br>![Admin overview](docs/screenshots/admin-overview.png) | **Admin user management**<br>![Admin users](docs/screenshots/admin-users.png) |

## System architecture

```mermaid
flowchart LR
    subgraph Browser
        UI[React SPA<br/>TypeScript, Tailwind, React Router]
    end

    NGINX[nginx<br/>serves SPA, proxies /api and /actuator]

    subgraph Backend["Spring Boot API :8080"]
        SEC[Security filter chain<br/>JWT, rate limit, correlation id]
        CTRL[REST controllers /api/v1]
        SVC[Domain services<br/>auth, resume, job, application,<br/>matching, interview, analytics, admin]
        FB[Deterministic fallbacks<br/>resume, local match,<br/>template questions, skill gap]
        JPA[Spring Data JPA repositories]
    end

    subgraph AI["FastAPI AI service :8000"]
        P[Parser + ATS analyzer]
        M[Hybrid matcher<br/>skills + TF-IDF]
        I[Interview prep + skill gap]
    end

    DB[(PostgreSQL 16<br/>Flyway migrations)]
    FS[(Resume file storage)]
    LLM[Optional OpenAI-compatible API<br/>template is the default]

    UI --> NGINX --> SEC --> CTRL --> SVC
    SVC --> FB
    SVC --> JPA --> DB
    SVC --> FS
    SVC -->|HTTP JSON + timeout| AI
    I -. optional .-> LLM
```

| Component | Responsibility |
| --- | --- |
| `frontend/` | Three role workspaces. Talks only to `/api/v1`; holds no secrets. |
| `backend/` | Owns identity, authorization, domain rules, transactions, persistence, file storage, audit log and orchestration of AI calls with timeouts and fallbacks. |
| `ai-service/` | Stateless analytics: resume parsing, ATS scoring, matching, skill gap and interview questions. Holds no user data and stores nothing. |
| `postgres` | Single source of truth. Schema created and validated by Flyway + Hibernate. |

More detail: [docs/architecture.md](docs/architecture.md).

### AI matching pipeline

```mermaid
flowchart LR
    A[Resume upload with consent] --> B[Text extraction<br/>PDFBox / Apache POI]
    B --> C[Cleaning and section split]
    C --> D[Skill extraction<br/>taxonomy + aliases]
    D --> E[TF-IDF vectorization<br/>unigrams + bigrams]
    E --> F[Cosine similarity<br/>resume vs job text]
    D --> G[Weighted skill coverage<br/>required + preferred]
    F --> H[Weighted combination]
    G --> H
    H --> I[Explainable result<br/>matched, missing, evidence,<br/>shared keywords, review notes]
```

**Scoring formula (reproducible):**

- `skill_score = 100 * (sum of weights of matched job skills) / (sum of all job skill weights)`. A skill counts as matched when it is in the candidate's skill list or found in the resume text through the taxonomy or its aliases. Each weight is clamped to `[0.1, 3.0]`.
- `text_score = 100 * cosine(tfidf(resume_text), tfidf(job_text))`, using scikit-learn `TfidfVectorizer` (`lowercase`, English stop words, `ngram_range=(1, 2)`, `sublinear_tf=True`, `max_features=20000`). Names, emails, phone numbers and links are redacted before vectorization.
- `overall_score = 0.65 * skill_score + 0.35 * text_score`.

**Worked example.** A job lists Java (required, weight 1.0), PostgreSQL (required, weight 1.0) and Docker (preferred, weight 0.5). A resume evidences Java and PostgreSQL but not Docker, and its TF-IDF cosine similarity with the job text is 0.40. Then `skill_score = 100 * 2.0 / 2.5 = 80`, `text_score = 40`, and `overall = 0.65 * 80 + 0.35 * 40 = 66.0`.

The result stores `matched_skills` with evidence, `missing_skills`, `shared_keywords`, `relevant_projects`, component scores, weights, `engine` (`ai-hybrid-tfidf`, or the Java fallback engine) and `needs_review=true` with a checklist for the recruiter. No protected characteristics are read or inferred.

**ATS compatibility formula:** the score out of 100 is the sum of six dimensions computed from the extracted text: resume structure (20), relevant keywords (20), section completeness (10), readability (15), formatting compatibility (15) and job skill alignment (20; neutral 10 when no job is selected). Every dimension returns notes, and the analysis returns prioritized recommendations. The UI states that the score is an internal compatibility estimate, not a verified result from a commercial ATS.

Tests in `ai-service/tests` cover score bounds, a weak resume scoring lower than a strong one against the same job, protected-characteristic exclusion, skill gap output and template fallback.

## Database design

```mermaid
erDiagram
    users ||--o{ user_roles : has
    roles ||--o{ user_roles : assigned
    users ||--o| candidate_profiles : "candidate profile"
    users ||--o| recruiter_profiles : "recruiter profile"
    users ||--o{ resumes : owns
    users ||--o{ candidate_skills : has
    skills ||--o{ candidate_skills : referenced
    users ||--o{ jobs : publishes
    jobs ||--o{ job_skills : requires
    skills ||--o{ job_skills : referenced
    jobs ||--o{ applications : receives
    users ||--o{ applications : submits
    resumes ||--o{ applications : "used in"
    resumes ||--o{ resume_analysis : analyzed
    jobs ||--o{ resume_analysis : "optional target"
    applications ||--o{ application_status_history : records
    users ||--o{ application_status_history : changes
    applications ||--o{ match_results : scored
    jobs ||--o{ match_results : "scored against"
    users ||--o{ match_results : "candidate"
    applications ||--o{ interviews : schedules
    users ||--o{ interviews : "scheduled by"
    users ||--o{ interview_questions : practices
    users ||--o{ practice_sessions : practices
    users ||--o{ notifications : receives
    users ||--o{ refresh_tokens : holds
    users ||--o{ audit_logs : acts
    users ||--o{ reported_content : reports
    jobs ||--o{ reported_content : "reported job"
    applications ||--o{ reported_content : "reported application"

    users {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar full_name
        boolean enabled
        timestamptz created_at
    }
    roles {
        bigint id PK
        varchar name UK
    }
    resumes {
        uuid id PK
        uuid candidate_id FK
        varchar file_name
        varchar storage_key
        text raw_text
        jsonb parsed_data
        boolean is_primary
        timestamptz consented_at
    }
    jobs {
        uuid id PK
        uuid recruiter_id FK
        varchar title
        varchar company
        text description
        varchar status
        timestamptz published_at
    }
    job_skills {
        uuid job_id PK
        bigint skill_id PK
        numeric weight
        boolean required
    }
    skills {
        bigint id PK
        varchar name UK
        varchar category
        varchar aliases
    }
    resume_analysis {
        uuid id PK
        uuid resume_id FK
        uuid job_id FK
        integer ats_score
        jsonb breakdown
        jsonb recommendations
    }
    applications {
        uuid id PK
        uuid job_id FK
        uuid candidate_id FK
        uuid resume_id FK
        varchar status
        numeric match_score
    }
    application_status_history {
        bigint id PK
        uuid application_id FK
        varchar from_status
        varchar to_status
        uuid changed_by FK
        text note
    }
    match_results {
        uuid id PK
        uuid application_id FK
        numeric overall_score
        numeric skill_score
        numeric text_score
        jsonb matched_skills
        jsonb missing_skills
        jsonb explanation
        boolean needs_review
        varchar engine
    }
    interviews {
        uuid id PK
        uuid application_id FK
        timestamptz scheduled_at
        integer duration_minutes
        varchar mode
        varchar status
    }
    notifications {
        uuid id PK
        uuid user_id FK
        varchar title
        text message
        boolean read
    }
    audit_logs {
        bigint id PK
        uuid actor_id FK
        varchar action
        varchar entity_type
        varchar entity_id
        jsonb metadata
    }
    reported_content {
        bigint id PK
        uuid reporter_id FK
        uuid job_id FK
        uuid application_id FK
        varchar reason
        varchar status
    }
```

Full schema: `backend/src/main/resources/db/migration/V1__init.sql` (20 tables with indexes and check constraints) and `V2__seed_roles_skills.sql` (roles and 38 skills). Table-by-table notes, indexes and transaction rules: [docs/database.md](docs/database.md).

## Engineering highlights

- **Why Spring Boot.** The backend carries the rules that must not fail silently: authorization, application stage transitions, consent and data deletion, audit logging. Spring Security method checks, declarative transactions, Bean Validation and JPA with Flyway give one clear place for each rule. Java 21 and a feature-oriented package layout (`auth`, `resume`, `job`, `application`, `matching`, `interview`, `notification`, `admin`, `audit`, ...) keep the code navigable.
- **Why PostgreSQL.** The data is relational and integrity-critical: one application per candidate per job, weighted job skills, ordered stage history and audit rows. PostgreSQL gives transactions, check and unique constraints, JSONB for flexible analysis payloads and strong indexing for filtered lists. Flyway owns the schema and Hibernate only validates it.
- **Why the AI service is independent.** Text analytics has a different ecosystem (scikit-learn, spaCy, Python document handling) and changes more often than the business rules. Keeping it stateless means it can be restarted or redeployed without data loss, and the backend stays the only component that can authorize access to data.
- **How authentication works.** BCrypt passwords, short-lived JWT access tokens, and opaque refresh tokens stored only as SHA-256 hashes. Every refresh rotates the token; presenting a revoked token revokes the whole token family. Disabling a user or changing roles revokes all refresh tokens. Role checks use `@PreAuthorize` on every controller method.
- **How database consistency is maintained.** Apply, stage changes, interview scheduling and resume deletion each run in one transaction. Stage changes lock the application row, validate the transition against the state machine and write history, notification and audit rows together.
- **How service failures are handled.** The backend calls the AI service with connect and read timeouts (default read timeout 20 seconds). Resume analysis, matching, skill gap and interview questions each have a deterministic Java fallback that returns the same response shape and records the engine that produced it. The optional LLM for interview questions falls back to templates on any error.
- **Trade-offs.**
  - Scores favour precision and explainability over learned ranking. The weights are simple, documented and testable; no training data or model hosting is needed.
  - Resume text extraction lives in the backend so upload validation, storage and deletion stay in one service. The AI service receives text, not files.
  - Refresh tokens are returned in JSON and kept in `localStorage` for simplicity. An httpOnly cookie design would be stricter but needs CSRF handling.
  - Rate limits are in-memory, which suits a single backend instance. Horizontal scaling needs a shared store such as Redis.
  - The frontend is one Vite bundle; route-level code splitting is a straightforward next step.

## Technology stack

| Layer | Technologies |
| --- | --- |
| Frontend | React 18, TypeScript 5.6, Vite 6, Tailwind CSS 3.4, React Router 6, Recharts, Lucide icons, hand-written shadcn-style components, Vitest, Testing Library, Playwright |
| Backend | Java 21, Spring Boot 3.3.5, Spring Security, Spring Data JPA, Hibernate, Flyway, PostgreSQL driver, JJWT, springdoc OpenAPI (Swagger UI), PDFBox, Apache POI, Bean Validation, JUnit 5, Mockito, H2 for fast tests |
| AI service | Python 3.12, FastAPI, Pydantic, scikit-learn, NumPy, spaCy `en_core_web_sm`, httpx, optional OpenAI-compatible client, pytest |
| Database | PostgreSQL 16, Flyway migrations |
| Infrastructure | Docker multi-stage images, Docker Compose, nginx, GitHub Actions CI |

## API documentation

Base path: `/api/v1`. Every response uses one envelope:

```json
{
  "success": true,
  "message": "OK",
  "data": {},
  "timestamp": "2026-12-18T19:33:09Z"
}
```

Interactive OpenAPI documentation: `/swagger-ui.html` (JSON at `/v3/api-docs`) when the backend runs. Full endpoint reference: [docs/api.md](docs/api.md).

**Sign in**

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"candidate@hiresense.dev","password":"Password123"}'
```

```json
{
  "success": true,
  "message": "Signed in",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "refreshToken": "xWSLxddb-PF1WXbH4aNKvK_JpqV3rrXZmk...",
    "tokenType": "Bearer",
    "expiresIn": 900,
    "user": { "id": "82790507-...", "email": "candidate@hiresense.dev", "fullName": "Maya Chen", "roles": ["CANDIDATE"], "enabled": true }
  },
  "timestamp": "2026-12-18T19:33:09Z"
}
```

**Public job search**

```bash
curl "http://localhost:8080/api/v1/jobs?q=engineer&remote=true&page=0&size=10"
```

```json
{
  "success": true,
  "message": "OK",
  "data": {
    "content": [
      {
        "id": "6acd03c5-2fa1-4e2a-bde6-b37103034ad3",
        "title": "Junior ML Engineer",
        "company": "Northwind Labs",
        "location": "Remote",
        "remote": true,
        "employmentType": "FULL_TIME",
        "experienceLevel": "JUNIOR",
        "status": "PUBLISHED",
        "skills": ["Python", "Machine Learning", "SQL", "FastAPI"]
      }
    ],
    "page": 0, "size": 10, "totalElements": 1, "totalPages": 1, "last": true
  },
  "timestamp": "2026-12-18T19:33:09Z"
}
```

**Match preview for a candidate** (`GET /api/v1/jobs/{jobId}/match-preview` with a Bearer token) returns the overall score, skill and text scores, matched and missing skills with evidence, and the explanation JSON shown in the UI. Protected resources return 404 when the caller is not allowed to see the record. Rate limited requests return 429; validation errors return 400 with field messages.

## Local setup

### Run with Docker Compose

Requirements: Docker with Compose v2.

```bash
cp .env.example .env
# Set a real JWT secret in .env:
#   openssl rand -base64 48
docker compose up --build
```

Open http://localhost:3000. Optional demo data: set `SEED_DEMO_DATA=true` in `.env` before the first start to create `candidate@hiresense.dev`, `recruiter@hiresense.dev`, `admin@hiresense.dev` (password `Password123`) and two published jobs. Keep it `false` in production.

| URL | What |
| --- | --- |
| http://localhost:3000 | Web app (nginx) |
| http://localhost:8080/api/v1 | Backend API |
| http://localhost:8080/swagger-ui.html | OpenAPI UI |
| http://localhost:8080/actuator/health | Backend health |
| http://localhost:8000/docs | AI service docs |
| http://localhost:8000/health | AI service health |

Stop with `docker compose down`. Add `-v` to also delete the database and resume storage volumes.

### Run without Docker

**AI service**

```bash
cd ai-service
python -m venv .venv
. .venv/Scripts/activate        # Linux/macOS: source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --port 8000
```

**Backend** (needs PostgreSQL 16 and a database named `hiresense`)

```bash
createdb -U hiresense hiresense
cd backend
POSTGRES_HOST=localhost POSTGRES_DB=hiresense POSTGRES_USER=hiresense POSTGRES_PASSWORD=... \
JWT_SECRET="$(openssl rand -base64 48)" \
  mvn spring-boot:run
```

Flyway creates and seeds the schema on start. Backend tests use an in-memory H2 profile and need no database:

```bash
cd backend && mvn test
```

**Frontend**

```bash
cd frontend
bun install        # or: npm install
bun run dev        # http://127.0.0.1:5173, proxies /api to http://localhost:8080
```

### Configuration

All settings are environment variables; see [.env.example](.env.example). Important ones:

| Variable | Default | Purpose |
| --- | --- | --- |
| `JWT_SECRET` | dev-only value for tests | HMAC secret, Base64, at least 32 bytes. Required by Compose. |
| `POSTGRES_*` | `hiresense` | Database connection (`SPRING_DATASOURCE_URL` overrides host, port and name). |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Allowed browser origins, comma separated. |
| `AI_SERVICE_URL` | `http://localhost:8000` | AI service base URL. |
| `AI_SERVICE_TIMEOUT_SECONDS` | `20` | Timeout before Java fallbacks are used. |
| `STORAGE_PATH` | `./storage` | Resume file storage directory. |
| `MAX_UPLOAD_SIZE_MB` | `5` | Upload limit. |
| `RATE_LIMIT_AUTH_PER_MINUTE` / `RATE_LIMIT_API_PER_MINUTE` | `20` / `120` | Per-IP limits. |
| `SEED_DEMO_DATA` | `false` | Create demo accounts and jobs. |
| `AI_PROVIDER` | `template` | `template` needs nothing; `openai` uses `OPENAI_API_KEY`, `OPENAI_MODEL`, `OPENAI_BASE_URL` on the AI service only. Any error falls back to templates. |

## Testing

| Command | What it runs | Verified result |
| --- | --- | --- |
| `cd backend && mvn test` | 19 backend tests on H2: API flow (registration validation, refresh rotation and reuse rejection, role guards, consent-gated resume upload, job publish, matching, application lifecycle, access control, withdrawals, resume deletion, fallbacks with AI down, admin tools), matching unit tests, resume extraction tests | 19 passed |
| `cd ai-service && pytest -q` | 22 AI service tests: parsing, skill extraction, redaction, injection detection, ATS bounds and penalties, hybrid matching, cosine similarity, protected-characteristic exclusion, skill gap, template interview provider and fallback, API endpoints | 22 passed |
| `cd frontend && bun run build` | TypeScript check and production build | passed |
| `cd frontend && bun run test` | 10 Vitest tests for shared components, score badges, match explanation and utilities | 10 passed |
| `cd frontend && bun run e2e` | 7 Playwright browser tests with real clicks and keyboard input: candidate registration, recruiter job creation and publishing, keyboard sign-in, consent-gated resume upload, ATS analysis, applying, recruiter stage changes, interview scheduling and completion, interview preparation and skill gap, admin overview and user search, resume deletion | 7 passed against the local stack |
| GitHub Actions `.github/workflows/ci.yml` | Backend tests, backend against PostgreSQL 16 with Flyway and demo seeding, AI service tests, frontend build and tests, Docker Compose stack with health checks and the Playwright suite | See the [CI workflow](https://github.com/sheranii/HireSense-Ai/actions/workflows/ci.yml) for the latest run |

Notes:

- The Playwright suite needs a running stack with `SEED_DEMO_DATA=true` (the admin test uses the demo administrator because public registration cannot create admins). Locally run `PW_CHANNEL=chrome bun run e2e` against the Vite dev server, or set `E2E_BASE_URL=http://127.0.0.1:3000` for the Docker Compose stack. In CI, Playwright installs its own Chromium.
- For the screenshots and earlier manual checks, the backend was also exercised against a real PostgreSQL 16.4 instance with Flyway migrations, Hibernate validation and the demo seeder. CI repeats the PostgreSQL 16 check on every push.
- The earlier report of the login submit button not reacting came from the preview tool used during development. A real Chrome session driven by Playwright submits the form with both a mouse click and the Enter key; both paths are now covered by the E2E suite.

## Deployment

The reference deployment is the four-container Docker Compose stack described above. The CI job `docker-e2e` builds every image, starts the stack and runs health checks and the browser suite on each push.

**Status: no live demo is deployed.** No hosting account, payment method or provider API token was available, and the project rules forbid entering billing details without approval.

Free-tier options checked in December 2026 and the practical path:

- **Railway Free** (1 project, 3 services, 0.5 GB RAM each, 0.5 GB volume, sleeps after idle) can host backend, AI service and PostgreSQL. The frontend can be served as a static build from **Cloudflare Pages** or **Netlify**.
- **Render Free** (512 MB RAM, sleeps after 15 minutes) can host the backend, but its free PostgreSQL expires after 30 days and there is no persistent disk for uploaded resumes.
- **Neon Free** offers a 1 GB PostgreSQL database that suspends after 5 minutes of idle time.
- A single free all-in-one host for four containers with a persistent volume and non-expiring PostgreSQL was not available without a card or a paid plan.

Resume files are stored on a local volume, so a host without persistent storage needs an S3-compatible storage adapter before production use. Full details and the production checklist: [docs/deployment.md](docs/deployment.md).

## Security and privacy

- **Consent first.** A resume is stored and processed only when the request includes `consent=true`; the consent time is saved. Candidates can delete a resume and all related analysis, match and application data at any time.
- **Authorization.** Every controller method has a role check. Recruiters see applications and resumes only for jobs they own; other records return 404. Candidates see only their own resumes and applications. Administrators cannot disable themselves or remove the ADMIN role, and public registration only creates candidates or recruiters.
- **Sessions.** BCrypt hashing, short-lived JWT access tokens, hashed rotating refresh tokens with reuse detection and family revocation, rate limits on auth and API routes, correlation id on every request.
- **Uploads.** PDF and DOCX only, validated by content type and extension, 5 MB default limit, generated storage names, authenticated downloads only, no resume content in logs.
- **Responsible AI.** Matching excludes protected characteristics. Resume and job text are treated as untrusted input: contact details are redacted, instruction-like text is detected and flagged, and optional LLM calls receive sanitized text without tool access. The template provider is the default and needs no key. Scores are advisory, `needs_review` is always true, and the interface states that a human decides.
- **Secrets.** No secret is compiled into the frontend. `.env` is git ignored and `.env.example` contains placeholders only.

Details: [docs/security.md](docs/security.md).

## Known limitations

- Resume text extraction runs in the Java backend for PDF and DOCX. Scanned image-only PDFs have no text layer and are rejected with a clear message instead of running OCR.
- Semantic similarity uses spaCy small-model vectors when available and falls back to TF-IDF only. It is a similarity signal, not an LLM judgement; `semantic_score` is `null` when vectors are unavailable.
- The default interview question provider is a deterministic template engine, clearly labelled `template` in the API and UI. It is not LLM-generated content. An OpenAI-compatible provider is optional.
- The frontend is served as one bundle (about 790 kB before gzip, 220 kB gzipped); route-level code splitting is not configured yet.
- Email notifications are not sent; all notifications are in-app.
- Refresh tokens are stored in `localStorage`. A stricter deployment could move them to httpOnly cookies; the API currently returns tokens in JSON.
- Redis is not required and not wired in; rate limits are in-memory per backend instance. Horizontal scaling would need a shared store.
- H2 is used for the fast backend unit and API tests. PostgreSQL behaviour is covered by the dedicated PostgreSQL CI job and the Compose E2E job.
- No live public deployment exists yet (see [Deployment](#deployment)).

## Future improvements

- Route-level code splitting for the frontend bundle.
- httpOnly cookie refresh tokens with CSRF protection.
- S3-compatible object storage behind the existing resume storage service, for hosts without persistent disks.
- Shared rate-limit store (for example Redis) for multi-instance backends.
- OCR for scanned PDF resumes.
- Email or webhook notifications for stage changes and interview invites.
- Recruiter-side saved filters and CSV export of the applicant list.
- More PostgreSQL-backed integration tests in the default Maven test run (for example with Testcontainers).

## Project ownership

- **Maintainer:** Sherani Goyal
- **GitHub:** [https://github.com/sheranii](https://github.com/sheranii)
- **Repository:** [https://github.com/sheranii/HireSense-Ai](https://github.com/sheranii/HireSense-Ai)
- **License:** [MIT](LICENSE)

Parts of the code, tests and documentation were developed with AI coding assistance and reviewed, run and verified by the maintainer.

## Documentation

- [Architecture](docs/architecture.md)
- [API reference](docs/api.md)
- [Database design](docs/database.md)
- [Security, privacy and responsible AI](docs/security.md)
- [Deployment and operations](docs/deployment.md)
- [Architecture decisions](docs/decisions.md)
- [Interview preparation guide](docs/interview-guide.md)

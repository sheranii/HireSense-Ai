# HireSense AI — Intelligent Recruitment and Resume Analysis Platform

HireSense AI is a full-stack recruitment platform with three workspaces:

- **Candidates** upload resumes with consent, get ATS feedback, preview explainable job matches, apply, track stages and prepare for interviews with role-specific questions and a skill-gap roadmap.
- **Recruiters** draft and publish jobs with weighted skills, filter applicants, read the match explanation for each applicant, move stages manually and schedule interviews.
- **Administrators** see live service health and counts, manage users and roles, resolve content reports and read audit logs.

Matching is explainable and human-led. The platform never auto-rejects or auto-hires, does not use protected characteristics, and works without any paid AI provider.

## Screenshots

Screenshots below were captured from the running stack (PostgreSQL 16 with Flyway migrations, Spring Boot backend, FastAPI AI service and the React frontend) using the demo data created by `SEED_DEMO_DATA=true`.

| Landing page | Candidate dashboard |
| --- | --- |
| ![Landing page](docs/screenshots/landing.png) | ![Candidate dashboard](docs/screenshots/candidate-dashboard.png) |
| **Resumes and consent-gated upload** | **Resume analysis with ATS breakdown** |
| ![Resumes](docs/screenshots/candidate-resumes.png) | ![Resume analysis](docs/screenshots/candidate-resume-analysis.png) |
| **Job detail with match preview before applying** | **Recruiter dashboard with live pipeline** |
| ![Job match preview](docs/screenshots/candidate-job-match.png) | ![Recruiter dashboard](docs/screenshots/recruiter-dashboard.png) |
| **Recruiter application review and stage control** | **Admin system overview** |
| ![Application review](docs/screenshots/recruiter-application-review.png) | ![Admin overview](docs/screenshots/admin-overview.png) |
| **Admin user management** | |
| ![Admin users](docs/screenshots/admin-users.png) | |

## Architecture

```mermaid
flowchart LR
    subgraph Browser
        UI[React SPA]
    end
    NGINX[nginx<br/>SPA + /api proxy]
    subgraph Backend["Spring Boot API :8080"]
        SEC[JWT auth, rate limit,<br/>correlation id]
        SVC[Domain services]
        FB[Deterministic fallbacks]
        JPA[JPA repositories]
    end
    subgraph AI["FastAPI AI service :8000"]
        P[Parser + ATS]
        M[Hybrid matcher]
        I[Interview prep + skill gap]
    end
    DB[(PostgreSQL 16)]
    FS[(Resume files)]
    LLM[Optional LLM<br/>template is default]

    UI --> NGINX --> SEC --> SVC
    SVC --> FB
    SVC --> JPA --> DB
    SVC --> FS
    SVC -->|HTTP JSON + timeout| AI
    I -. optional .-> LLM
```

More detail: [docs/architecture.md](docs/architecture.md).

### Stack

| Layer | Technology |
| --- | --- |
| Frontend | React 18, TypeScript 5.6, Vite 6, Tailwind CSS 3.4, React Router 6, Recharts, Lucide icons, Vitest + Testing Library |
| Backend | Java 21, Spring Boot 3.3.5, Spring Security, Spring Data JPA, Flyway, PostgreSQL driver, JJWT, springdoc OpenAPI, PDFBox, Apache POI |
| AI service | Python 3.12, FastAPI, Pydantic, spaCy, scikit-learn, NumPy, optional OpenAI-compatible client |
| Infrastructure | Docker multi-stage images, Docker Compose, nginx, GitHub Actions CI |

## Data model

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

Full schema: `backend/src/main/resources/db/migration/V1__init.sql` (20 tables with indexes and check constraints) and `V2__seed_roles_skills.sql` (roles and 38 skills).

## Quick start with Docker Compose

Requirements: Docker with Compose v2.

```bash
cp .env.example .env
# Set a real JWT secret in .env:
#   openssl rand -base64 48
docker compose up --build
```

Open http://localhost:3000. Optional demo data: set `SEED_DEMO_DATA=true` in `.env` before the first start to create `candidate@hiresense.dev`, `recruiter@hiresense.dev`, `admin@hiresense.dev` (password `Password123`) and two published jobs.

| URL | What |
| --- | --- |
| http://localhost:3000 | Web app |
| http://localhost:8080/api/v1 | Backend API |
| http://localhost:8080/swagger-ui.html | OpenAPI UI |
| http://localhost:8080/actuator/health | Health |
| http://localhost:8000/docs | AI service docs |

Stop with `docker compose down`. Add `-v` to also delete the database and resume storage volumes.

## Local development without Docker

**AI service**

```bash
cd ai-service
python -m venv .venv
. .venv/Scripts/activate        # Linux/macOS: source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --port 8000
```

**Backend** (needs PostgreSQL and a database named `hiresense`)

```bash
cd backend
POSTGRES_HOST=localhost POSTGRES_DB=hiresense POSTGRES_USER=hiresense POSTGRES_PASSWORD=... \
  mvn spring-boot:run
```

Flyway creates and seeds the schema on start. Tests use an in-memory H2 profile and need no database:

```bash
cd backend && mvn test
```

**Frontend**

```bash
cd frontend
bun install        # or: npm install
bun run dev        # http://127.0.0.1:5173, proxies /api to http://localhost:8080
```

## Tests and checks

| Command | What it runs |
| --- | --- |
| `cd backend && mvn test` | 19 backend tests: API flow (auth, resumes, jobs, matching, applications, interviews, admin, privacy), matching unit tests, resume extraction tests |
| `cd ai-service && pytest -q` | 22 AI service tests: parser, ATS, matching, interview generation, API endpoints |
| `cd frontend && bun run build` | TypeScript check and production build |
| `cd frontend && bun run test` | Vitest component and utility tests |

GitHub Actions (`.github/workflows/ci.yml`) runs all three suites, a job that starts the packaged backend against PostgreSQL 16 to apply Flyway migrations and check `/actuator/health` and `/api/v1/jobs`, and a Docker Compose build job.

## Configuration

All settings are environment variables; see [.env.example](.env.example). Important ones:

| Variable | Default | Purpose |
| --- | --- | --- |
| `JWT_SECRET` | dev-only placeholder in `application.yml` | HMAC secret, Base64, at least 32 bytes. Required by Compose. |
| `POSTGRES_*` | `hiresense` | Database connection. |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Allowed browser origins, comma separated. |
| `AI_SERVICE_URL` | `http://localhost:8000` | AI service base URL. |
| `AI_SERVICE_TIMEOUT_SECONDS` | `20` | Timeout before Java fallbacks are used. |
| `STORAGE_PATH` | `./storage` | Resume file storage directory. |
| `MAX_UPLOAD_SIZE_MB` | `5` | Upload limit. |
| `RATE_LIMIT_AUTH_PER_MINUTE` / `RATE_LIMIT_API_PER_MINUTE` | `20` / `120` | Per-IP limits. |
| `SEED_DEMO_DATA` | `false` | Create demo accounts and jobs. |
| `AI_PROVIDER` | `template` | `template` needs nothing; `openai` uses `OPENAI_API_KEY`, `OPENAI_MODEL`, `OPENAI_BASE_URL`. Any error falls back to templates. |

## Security and privacy highlights

- Candidate consent is required before any resume is stored or processed. Candidates can delete a resume together with its text, analyses and related application data.
- Recruiters only see applications for jobs they own; other records return 404.
- Refresh token rotation with reuse detection and token family revocation.
- Passwords are BCrypt hashed. Rate limits on auth and API routes. Correlation id on every request.
- Audit log for sign-ins, resume operations, job and stage changes, interview changes, admin actions and reports.
- No secrets in the frontend bundle. `.env` is git-ignored.

Details: [docs/security-and-privacy.md](docs/security-and-privacy.md).

## Documentation

- [Architecture](docs/architecture.md)
- [API reference](docs/api.md)
- [Security, privacy and responsible AI](docs/security-and-privacy.md)
- [Architecture decisions](docs/decisions.md)
- [Deployment and operations](docs/deployment.md)

## Known limitations

- Resume text extraction runs in the Java backend for PDF and DOCX. Scanned image-only PDFs have no text layer and are rejected with a clear message instead of running OCR.
- Semantic similarity uses spaCy small-model vectors when available and falls back to TF-IDF only. It is a similarity signal, not an LLM judgement.
- The frontend is served as one bundle (about 790 kB before gzip, 220 kB gzipped); route-level code splitting is not configured yet.
- Email notifications are not sent; all notifications are in-app.
- Refresh tokens are stored in `localStorage`. A stricter deployment could move them to httpOnly cookies; the API currently returns tokens in JSON.
- Redis is not required and not wired in; rate limits are in-memory per backend instance. Horizontal scaling would need a shared store.
- The backend test suite runs on H2. PostgreSQL behaviour is covered by the CI job that boots the packaged app against PostgreSQL 16 and applies Flyway migrations, not by the unit test run.

## License

MIT — see [LICENSE](LICENSE).

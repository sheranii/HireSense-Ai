# Interview preparation guide

This guide explains what is actually implemented in HireSense AI, so the maintainer can describe the system accurately in an interview. Every class, path and number below refers to code in this repository. Where a number depends on configuration, the default is shown.

## 1. Project introduction (30–60 second answer)

"HireSense AI is a recruitment platform with three workspaces: candidates, recruiters and administrators. Candidates upload PDF or DOCX resumes with explicit consent. The backend extracts the text and calls a Python FastAPI service that parses sections, extracts skills from a controlled taxonomy, computes an ATS compatibility score and runs a hybrid matcher. The matcher combines weighted skill coverage with TF-IDF cosine similarity, so 65% of the score is skill evidence and 35% is text similarity. Every match result stores matched skills, missing skills, evidence, shared keywords and a human-review checklist. Recruiters see that explanation, move applications through a validated stage machine, and schedule interviews. The platform never auto-rejects anyone and works without any paid AI provider because every AI call has a deterministic Java fallback. The stack is React and TypeScript on the frontend, Java 21 and Spring Boot 3 with PostgreSQL and Flyway on the backend, and FastAPI with scikit-learn for the AI service. Docker Compose runs the four containers, and GitHub Actions runs unit tests, a PostgreSQL 16 job, and a Compose job with Playwright end-to-end tests."

## 2. End-to-end request flow

Example: a candidate uploads a resume.

1. React page `frontend/src/pages/candidate/Resumes.tsx` sends `POST /api/v1/resumes` as multipart form data with the file and `consent=true`. The API client (`frontend/src/lib/api.ts`) adds the Bearer access token from `localStorage`.
2. nginx (in Compose) or the Vite dev proxy forwards `/api/...` to the Spring Boot backend on port 8080.
3. The security filter chain runs: `CorrelationIdFilter` adds a request id, `RateLimitFilter` applies per-IP limits, `JwtAuthenticationFilter` validates the access token and fills the `SecurityContext`.
4. `ResumeController` checks `@PreAuthorize` role access and delegates to `ResumeService`.
5. `ResumeService` validates consent, file type (`application/pdf` or DOCX) and size (5 MB default). `FileStorageService` saves the file under `STORAGE_PATH` with a generated name. `ResumeTextExtractor` (PDFBox for PDF, Apache POI for DOCX) extracts plain text.
6. The service calls the AI service through `AiClient` (`RestClient` with connect and read timeouts, read timeout 20 seconds by default) for `POST /parse` and `POST /analyze`. If either call fails or times out, `ResumeFallback` builds the same response shape from the extracted text. The record stores which engine ran (`ai-spacy`, `ai-tfidf`, `ai-hybrid-tfidf`, or `fallback`).
7. Skills found in the resume are merged into `candidate_skills` with `source=RESUME`; a manual skill is never downgraded.
8. The service saves the `resumes` row (including `consented_at`) and a `resume_analysis` row, writes an audit entry and returns the API envelope.

## 3. Authentication flow

1. `POST /api/v1/auth/register` accepts `CANDIDATE` or `RECRUITER` only. Passwords are hashed with BCrypt.
2. `POST /api/v1/auth/login` checks the password and returns an access token (JWT, 15 minutes), a refresh token (random opaque string, 7 days) and the user with roles.
3. The frontend stores the tokens in `localStorage` under `hs_access_token`, `hs_refresh_token` and `hs_user`.
4. Protected requests send `Authorization: Bearer <accessToken>`. `JwtAuthenticationFilter` validates signature, expiry and `type=access`, loads the user through `CustomUserDetailsService` and sets a `UserPrincipal` with authorities such as `ROLE_CANDIDATE`.
5. On a 401, the frontend calls `POST /api/v1/auth/refresh` once (single in-flight refresh promise), stores the new pair and retries the original request once.
6. `POST /api/v1/auth/logout` revokes the refresh token.

## 4. JWT and refresh token explanation

- **Access token (JWT).** `JwtService.createAccessToken` sets subject = user id, and claims `email`, `roles`, `type=access`, `iat` and `exp`. It is signed with an HMAC key derived from `JWT_SECRET` (Base64, at least 32 bytes). JJWT's `Keys.hmacShaKeyFor` chooses HS256 for 32–47 byte keys, HS384 for 48–63 bytes and HS512 for 64+ bytes. The token is stateless: the backend does not look it up in the database.
- **Refresh token.** Generated with `SecureRandom`, URL-safe Base64. Only its SHA-256 hash is stored in `refresh_tokens`, together with `user_id`, `family_id`, `expires_at`, `revoked` and `replaced_by`.
- **Rotation.** Each successful refresh marks the old token revoked, sets `replaced_by`, and inserts a new token in the same `family_id`.
- **Reuse detection.** If a token that is already revoked is presented, `TokenFamilyRevoker` revokes every active token of that family in a `REQUIRES_NEW` transaction, so the revocation commits before the request returns 401. A stolen refresh token can be used at most once before the whole session is invalidated.
- **Revocation on account changes.** Disabling an account or changing roles revokes all refresh tokens for the user, forcing re-authentication.

## 5. Database relationships

Key relationships (full table list in [database.md](database.md)):

- `users` N:M `roles` through `user_roles`.
- `users` 1:1 `candidate_profiles` or `recruiter_profiles`.
- `users` (candidate) 1:N `resumes`; `resumes` 1:N `resume_analysis`.
- `users` (recruiter) 1:N `jobs`; `jobs` N:M `skills` through `job_skills` with `weight` and `required`.
- `users` (candidate) N:M `skills` through `candidate_skills` with `source`.
- `jobs` 1:N `applications`; `users` (candidate) 1:N `applications`; unique `(job_id, candidate_id)`.
- `applications` 1:N `application_status_history`, `match_results`, `interviews`.
- `users` 1:N `notifications`, `refresh_tokens`, `interview_questions`, `practice_sessions`.
- `users` (actor) 1:N `audit_logs`.
- `users` 1:N `reported_content`; a report targets either a job or an application (check constraint).

Why these choices: a candidate applies once per job (unique constraint), a job has weighted skills (join table with attributes), and match results are versioned so a recompute keeps history (newest row wins).

## 6. Spring Boot architecture

Feature-oriented packages under `backend/src/main/java/com/hiresense/`:

| Package | Main classes | Role |
| --- | --- | --- |
| `auth` | `AuthController`, `AuthService`, `RefreshToken`, `TokenFamilyRevoker` | Registration, login, refresh rotation, logout |
| `security` | `JwtService`, `JwtAuthenticationFilter`, `RateLimitFilter`, `CorrelationIdFilter` | Tokens, filters, rate limiting |
| `config` | `SecurityConfig`, `AppProperties`, `DataSeeder`, `OpenApiConfig` | CORS, stateless sessions, seeding, Swagger |
| `user` | `User`, `Role`, `ProfileController` | Accounts and role profiles |
| `skill` | `Skill`, `CandidateSkill`, `CandidateSkillController` | Taxonomy and candidate skills |
| `resume` | `ResumeService`, `ResumeTextExtractor`, `FileStorageService`, `ResumeFallback` | Upload, extraction, analysis, deletion |
| `job` | `JobController`, `JobService`, `Job`, `JobSkill` | Draft, publish, close, public search |
| `application` | `ApplicationService`, `Application`, `ApplicationStatusHistory` | Apply, withdraw, stage machine |
| `matching` | `MatchingService`, `RecommendationService`, `SkillGapService` | Match orchestration with Java fallback, recommendations, gap |
| `interview` | `InterviewService`, `InterviewPrepService` | Scheduling and question generation with template fallback |
| `analytics` | `AnalyticsService` | Real dashboard metrics from SQL/JPQL queries |
| `notification`, `audit`, `admin` | Repositories, `AuditService`, `AdminController` | In-app notifications, audit trail, admin tools |
| `ai` | `AiClient` | HTTP client with timeouts to FastAPI |
| `common` | `ApiResponse`, `ApiException`, `GlobalExceptionHandler`, `PageResponse` | Envelope, error mapping, pagination |

Layering: controllers hold validation and authorization annotations only; services hold transactions and business rules; repositories are Spring Data JPA interfaces. `GlobalExceptionHandler` converts `ApiException`, validation errors and unexpected errors into the same envelope without stack traces.

## 7. AI matching algorithm with a numerical example

Constants in `ai-service/app/matching.py`: `SKILL_WEIGHT = 0.65`, `TEXT_WEIGHT = 0.35`.

Steps:

1. Redact personal data (names, email, phone, links) and lowercase the resume.
2. For each job skill (name, aliases, weight clamped to 0.1–3.0): matched if the skill is in the candidate's skill list or found in the resume text through taxonomy/alias word-boundary matching. Record evidence text.
3. `skill_score = 100 * matched_weight / total_weight`. If the job has no skills, `skill_score = 0`.
4. `text_score = 100 * tfidf_cosine(resume_text, job_text)`.
5. `overall_score = 0.65 * skill_score + 0.35 * text_score`.

Worked example:

- Job: Java (required, weight 1.0), PostgreSQL (required, weight 1.0), Docker (preferred, weight 0.5). Total weight = 2.5.
- Resume: has Java and PostgreSQL, no Docker. Matched weight = 2.0.
- `skill_score = 100 * 2.0 / 2.5 = 80.0`.
- TF-IDF cosine similarity = 0.40, so `text_score = 40.0`.
- `overall = 0.65 * 80 + 0.35 * 40 = 52 + 14 = 66.0`.

The response also includes matched skills with evidence, missing skills, shared non-skill keywords, relevant projects, weights, the privacy note, the disclaimer and `needs_review=true`.

**Why not an LLM score?** The score must be deterministic, explainable, cheap and free. Reviewers can recompute it by hand from the stored inputs. An optional LLM is used only to draft interview practice questions, and any error falls back to templates.

## 8. TF-IDF explanation

TF-IDF = term frequency × inverse document frequency. A term that appears often in a document but rarely across documents gets a high weight; common words get low weight.

Implementation in `matching.py`:

```python
TfidfVectorizer(lowercase=True, stop_words="english", ngram_range=(1, 2),
                sublinear_tf=True, max_features=20_000,
                token_pattern=r"(?u)\b[a-zA-Z][a-zA-Z0-9+#.]{1,}\b")
matrix = vectorizer.fit_transform([resume_text, job_text])
```

- The two documents are fitted together, so the vocabulary is the union of their terms (unigrams and bigrams).
- `sublinear_tf=True` replaces raw count `tf` with `1 + log(tf)`, so repeating a word many times gives diminishing returns.
- `ngram_range=(1, 2)` captures phrases such as "spring boot" in addition to single tokens.
- English stop words are removed.
- The token pattern keeps `c++`, `c#` and `.net`-like terms intact.
- Contact details are redacted before vectorization.
- If the vocabulary is empty (for example only stop words), similarity is 0.

## 9. Cosine similarity explanation

Each document becomes a sparse vector of TF-IDF weights. Cosine similarity is the cosine of the angle between the two vectors:

`cos(θ) = (A · B) / (||A|| * ||B||)`

It ranges from 0 (no shared terms) to 1 (same direction). It ignores document length because the vectors are normalized by their norms. TF-IDF values are non-negative, so the result cannot be negative; the code clamps it to `[0, 1]` and converts it to a 0–100 text score. A resume and job description that share "spring boot", "postgresql", "rest api" score higher than two documents that share no terms.

## 10. ATS scoring methodology

`ai-service/app/ats.py` computes an integer score out of 100 as the sum of six dimensions from the extracted text:

| Dimension | Max | How it is computed |
| --- | --- | --- |
| Resume structure | 20 | Section headings found: experience 5, education 4, skills 4, projects 3, summary 2, plus 2 when experience, education and skills all exist |
| Relevant keywords | 20 | Up to 14 points for recognised taxonomy skills (2 each), up to 6 points for distinct action verbs (built, led, improved, ...) |
| Section completeness | 10 | 2 each for a substantial summary, skills with at least 3 skills, education, experience and projects |
| Readability | 15 | Base from word count (short resumes lose points, 300–1000 words is best), plus sentence length and bullet count |
| Formatting compatibility | 15 | Starts at 15, penalties for table-like pipe rows, broken characters, very long lines and irregular spacing |
| Job skill alignment | 20 | Share of skills recognised in the target job that appear in the resume; neutral 10 when no job is selected or no skills are recognised |

Each dimension returns `label`, `score`, `max` and `notes`. The analysis returns prioritized recommendations (`HIGH`, `MEDIUM`, `LOW`). If the AI service is unavailable, `ResumeFallback` in Java computes the same structure from regex section detection and the backend skill taxonomy.

The UI text on the resume analysis page states: "This score is an internal compatibility estimate for improvement. It is not a verified result from a commercial ATS and not a hiring decision."

## 11. API design decisions

- One base path `/api/v1`; one response envelope `{success, message, data, timestamp}` for success and errors.
- Resource-oriented endpoints grouped by role: `/auth`, `/resumes`, `/jobs`, `/applications`, `/interview-prep`, `/recruiter/...`, `/admin/...`.
- Consistent status codes: 200/201, 400 validation with `data.fields`, 401/403, 404 when a record is not visible to the caller (does not reveal existence), 409 conflict (duplicate application), 429 rate limit, 5xx generic message.
- Pagination: `page`, `size`, `sort` handled by `PageResponse` with `content`, `page`, `size`, `totalElements`, `totalPages`, `last`.
- Swagger/OpenAPI through springdoc at `/swagger-ui.html` and `/v3/api-docs`.
- AI service has its own smaller JSON contract (`/parse`, `/analyze`, `/match`, `/skill-gap`, `/interview`), validated with Pydantic models and payload size limits.
- CORS restricted by `CORS_ALLOWED_ORIGINS`; in Compose the browser calls one origin and nginx proxies `/api`.

## 12. Security considerations

- BCrypt password hashing; password rule of at least 8 characters with a letter and a number.
- Short-lived JWT access tokens, hashed rotating refresh tokens with family revocation.
- `@PreAuthorize` role checks on every controller method; ownership checks in services return 404 for other users' records.
- Recruiters only see applications, resumes and interviews for jobs they own.
- Public registration accepts only `CANDIDATE` and `RECRUITER`. Admins cannot disable themselves or remove the ADMIN role.
- Upload validation: content type, extension and size; generated storage names; files stored outside the database and served only through an authenticated endpoint; no resume text in logs.
- Consent flag required to store or process a resume; deletion removes file, text, analyses, match results, interviews, history and dependent applications in one transaction.
- Input validation with Bean Validation; JPA parameter binding prevents SQL injection; React escapes output and no `dangerouslySetInnerHTML` is used.
- Rate limiting on auth and API routes; correlation id on every request for tracing.
- Audit log for sign-ins, resume actions, job changes, stage changes, interview changes, admin actions and reports.
- AI inputs: contact redaction, injection-pattern detection, length limits, untrusted text wrapped in tags for the optional LLM, no tool access for the LLM.
- Protected characteristics are never used by the matcher; the matching payload contains only job text, job skills, candidate skills, resume text and parsed projects.
- Secrets come from environment variables; `.env` is git ignored.

## 13. Deployment architecture

- `docker-compose.yml` defines `postgres` (16-alpine), `ai-service`, `backend` and `frontend` (nginx).
- Backend waits for the PostgreSQL health check; the AI service may start at the same time because the backend degrades gracefully.
- nginx serves the SPA and proxies `/api/` and `/actuator/` to `backend:8080`.
- Volumes: `pgdata` and `resume_storage`.
- GitHub Actions CI has five jobs: backend tests (H2), backend on PostgreSQL 16 with Flyway and demo seeding, AI service pytest, frontend build and Vitest, and a Compose job that builds all images, waits for health endpoints and runs the Playwright E2E suite against the nginx frontend.
- Free hosting research (December 2026): Railway Free (3 services, 0.5 GB each, sleeps), Render Free (512 MB, Postgres expires after 30 days), Neon Free (1 GB Postgres), Koyeb needs a paid plan for new accounts. No provider account or payment method was available, so the project is not deployed publicly. A practical free path is static frontend on Cloudflare Pages or Netlify plus backend, AI service and PostgreSQL on Railway, with object storage replacing the local resume volume for durability.

## 14. Challenges encountered

- **Schema drift between H2 and PostgreSQL.** Hibernate `validate` caught differences (column `read` for `isRead`, JPQL parameters inferred as `bytea` for null strings on PostgreSQL). Fixed with explicit `@Column(name = "read")` and JPQL `cast(:param as string)`. The lesson: test on the real database engine.
- **Resume deletion with many dependants.** A resume is referenced by analyses, applications, match results, status history and interviews. The service deletes dependants explicitly in one transaction, so behaviour is the same on PostgreSQL and H2.
- **Keeping the product working without an AI provider.** Each AI feature has a Java fallback with the same response shape and records its engine name. This also makes tests deterministic when the AI service is absent.
- **Consent and ownership rules.** Enforced in services and covered by tests: upload without consent is rejected, a recruiter cannot read another recruiter's application, a candidate cannot see another candidate's application.
- **CI environment difference.** Pytest on Windows found the `app` package in the working directory, but the Linux runner did not. Added `ai-service/pytest.ini` with `pythonpath = .`.
- **Browser automation false alarm.** A preview tool did not trigger the login button. A real Chrome session driven by Playwright submits the form with a click and with Enter; both paths are now part of the E2E suite, which also confirmed no application bug existed.

## 15. Bugs fixed and their root causes

1. `notifications.is_read` entity field mapped to a non-existent column. Root cause: Hibernate default naming for a boolean field named `isRead`. Fix: `@Column(name = "read")`.
2. JPQL filters with nullable string parameters failed on PostgreSQL with a `bytea` comparison error. Root cause: PostgreSQL cannot infer the type of a null parameter. Fix: `cast(:param as string)` in the affected queries.
3. Public skill taxonomy returned 401. Root cause: the endpoint was not in the `permitAll` list. Fix: permit `GET /api/v1/jobs/skills/taxonomy` in `SecurityConfig`.
4. AI service tests failed on the Linux CI runner with `ModuleNotFoundError: app`. Root cause: `pytest` did not add the service directory to `sys.path`. Fix: `pytest.ini` with `pythonpath = .`.
5. The ATS analysis screen did not state that the score is not a commercial ATS result. Root cause: wording only said "not a hiring decision". Fix: updated the disclaimer and asserted it in the E2E test.
6. `.env.example` began with a stray `[TEMPLATE]` line. Fix: removed it.

## 16. Architectural trade-offs

- Explainable deterministic matching over a trained model: lower ceiling on semantic nuance, much higher trust, zero training data and no paid API.
- Modular monolith plus one stateless analytics service: simpler than microservices, still isolates Python dependencies; one deployment unit for business rules.
- Resume text extraction in Java: keeps upload, storage, consent and deletion in one service; the Python service receives text, not files.
- Refresh tokens in JSON and `localStorage`: simple and works for a SPA, but httpOnly cookies with CSRF protection would be stricter.
- In-memory rate limiting: no Redis dependency for one instance, but limits are per instance.
- H2 for fast unit/API tests plus real PostgreSQL jobs in CI: fast local feedback, with PostgreSQL behaviour still verified on every push.
- Single frontend bundle: simple build, about 790 kB raw / 220 kB gzipped; route-level code splitting is the next optimisation.

## 17. Potential scalability improvements

- Replace in-memory rate limiting with Redis (for example bucket4j or Spring Data Redis) for multiple backend instances.
- Move resume files to S3-compatible storage behind `FileStorageService`.
- Add read replicas or connection pooling (PgBouncer) for PostgreSQL; index and paginate all lists (already done for jobs, applications, notifications, audit logs).
- Cache skill taxonomy and job lists; add a CDN for the static frontend.
- Move match computation to an async queue for bulk recruiter actions.
- Route-level code splitting in the frontend and lazy-load Recharts.
- Run Flyway migrations as a separate deployment step before rolling out multiple replicas.

## 18. Common interview questions and answers

**Why Spring Boot and not Node or Django?**
The core rules are transactional and security-heavy: authorization, stage transitions, consent and deletion. Spring Security, declarative transactions, Bean Validation, JPA and Flyway give one consistent place for each rule, and Java 21 is common in backend engineering roles. The analytics part still uses Python where its libraries are stronger.

**Why is the AI service separate?**
Text processing uses scikit-learn and spaCy. Separating it keeps the backend free of Python tooling, lets the analytics code change independently, and shows a clear service boundary. Every call is stateless and has a fallback.

**How do you stop one recruiter from seeing another recruiter's applicants?**
Every controller method requires the recruiter role, and services load the job or application and compare the owning recruiter id with the authenticated user id. A mismatch returns 404, not 403, so the caller cannot confirm the record exists. The API flow test checks this.

**How does the system prevent automatic rejection?**
There is no reject-by-score code path. `needs_review` is always true, stage changes require a recruiter action, and the UI states that scores are advisory.

**What happens if the AI service is down?**
`AiClient` times out (20 seconds read, 3 seconds connect by default) and throws. Each caller (`ResumeService`, `MatchingService`, `InterviewPrepService`, `SkillGapService`) catches the failure and builds a deterministic result in Java, recording the engine name. The API flow test runs with `AI_SERVICE_URL` pointing to a closed port and verifies upload, analysis, matching, dashboards, skill gap and interview questions still work.

**How does refresh token rotation work?**
The token is random, stored as a SHA-256 hash with a family id. Refresh revokes the old token and returns a new one in the same family. Presenting a revoked token triggers family revocation in a new transaction, so the whole session is closed.

**How is the matching score calculated?**
`0.65 * weighted skill match + 0.35 * TF-IDF cosine similarity * 100`. Work through the numeric example in section 7.

**What is TF-IDF and why use it here?**
It weights terms by how often they appear in one document against how common they are across the compared documents. It is simple, fast, needs no training, works offline, and gives a stable similarity signal between resume text and job text.

**How do you keep PostgreSQL and JPA in sync?**
Flyway owns the schema; Hibernate runs with `ddl-auto=validate` and fails startup if an entity does not match. Migrations are tested by the CI job that boots the packaged backend against PostgreSQL 16.

**How do you handle concurrent stage updates?**
Stage changes run in a transaction and lock the application row pessimistically before validating the transition against the allowed state machine, then write the history, notification and audit rows.

**How is privacy handled?**
Consent is required before storage or processing. Candidates can delete a resume and all related data. Recruiters only see a resume through an application to their own job. Contact details are redacted before matching. Audit logs exclude passwords and tokens. No resume content is written to logs.

**What would you change with more time?**
Route-level code splitting, httpOnly cookie refresh tokens, S3-compatible storage, Redis rate limiting, OCR for scanned PDFs, email notifications, a public deployment with a real domain, and Testcontainers-based PostgreSQL tests in the Maven suite.

**What was the hardest bug?**
The PostgreSQL-specific failures found by real-database verification: a boolean field mapped to the wrong column name and null string JPQL parameters inferred as `bytea`. Both passed on H2 and failed on PostgreSQL, which is why the CI now boots the real database on every push.

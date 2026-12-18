# Architecture decisions

Short records of the main choices made while building HireSense AI.

## ADR-001: Three services, one database

**Context.** The stack brief asks for a Java Spring Boot backend, a Python AI service and a React frontend.

**Decision.** Keep all business rules, authorization and persistence in Spring Boot. Keep the Python service stateless and purely analytical. All data lives in PostgreSQL.

**Consequences.** The AI service can be restarted or redeployed without data loss. The backend enforces access control in one place. Every AI call needs a timeout and a fallback.

## ADR-002: Explainable hybrid matching instead of a black-box score

**Decision.** Overall score is a weighted combination of weighted skill overlap and text similarity (TF-IDF, with optional spaCy vector similarity when available). Every result stores matched skills, missing skills, per-component scores and an explanation JSON, and sets `needs_review=true`.

**Consequences.** Recruiters can see why an applicant matched. The same input gives the same score. Scores cannot auto-reject anyone.

## ADR-003: Java fallbacks for every AI feature

**Decision.** `ResumeFallback`, `MatchingService.localMatch`, `InterviewPrepService.templateQuestions` and `SkillGapService.fallback` produce the same response shapes as the AI service. The AI service itself also has a template interview provider.

**Consequences.** The app is fully usable without any external AI provider or paid key, and survives AI service downtime. Responses record which engine produced them.

## ADR-004: PostgreSQL with Flyway, H2 only for fast tests

**Decision.** Production and Compose use PostgreSQL with `hibernate.ddl-auto=validate` and Flyway migrations `V1__init.sql` and `V2__seed_roles_skills.sql`. Unit and API flow tests use H2 in PostgreSQL mode with `create-drop` so they run without external services.

**Consequences.** Tests are fast but do not prove PostgreSQL-specific SQL. CI adds a job that starts the packaged backend against PostgreSQL 16 and checks `/actuator/health` and `/api/v1/jobs`.

## ADR-005: Refresh token rotation with family revocation

**Decision.** Refresh tokens are stored hashed, rotated on use, and linked by family. Reuse of an old token revokes all active tokens for the user. The revocation runs in `REQUIRES_NEW` so it commits before the 401 response.

**Consequences.** Stolen refresh tokens can be used at most once before the session is invalidated.

## ADR-006: Public registration for candidates and recruiters only

**Decision.** `POST /auth/register` accepts `CANDIDATE` or `RECRUITER`. Administrators are created by seeding or by an existing administrator changing roles.

**Consequences.** The admin role cannot be self-assigned. Admin accounts cannot be disabled or demoted through the API.

## ADR-007: Manual resume deletion cascade

**Decision.** Deleting a resume removes dependents explicitly in the service (interviews, status history, match results, applications, analyses) before deleting the resume, in one transaction.

**Consequences.** Behaviour is identical on PostgreSQL (where DB `ON DELETE CASCADE` also exists) and H2 tests, and notifications/audit entries still reference the candidate rather than orphaned rows.

## ADR-008: Hand-written shadcn-style components

**Decision.** Use Tailwind CSS with CSS variables and small typed components (button, card, badge, form, feedback, toast) built on `class-variance-authority`, `clsx` and `tailwind-merge` instead of pulling in the full Radix dependency set.

**Consequences.** Fewer dependencies and full control of the dark theme and bundle. Dialog and toast behaviour is implemented in the project.

## ADR-009: Skills taxonomy with aliases, stored as text

**Decision.** Seeded taxonomy of 38 skills with a pipe-separated `aliases` column. Matching expands aliases (for example `js` -> `javascript`). Unknown skills are stored in the same table with category `Custom` or `Extracted`.

**Consequences.** Works identically on PostgreSQL and H2 and supports synonyms without a separate table.

## ADR-010: Docker Compose as the reference deployment

**Decision.** Four containers: PostgreSQL, AI service, backend, frontend behind nginx. nginx proxies `/api` to the backend so the browser uses one origin. The backend container runs as a non-root user with a persistent storage volume.

**Consequences.** One command starts the whole stack. Secrets come from `.env`; Compose refuses to start without `JWT_SECRET`.

# Database design

PostgreSQL 16 is the single source of truth. The schema is owned by Flyway and validated by Hibernate (`hibernate.ddl-auto=validate`) on every start.

| Migration | Purpose |
| --- | --- |
| `backend/src/main/resources/db/migration/V1__init.sql` | 20 tables, primary and foreign keys, unique and check constraints, indexes |
| `backend/src/main/resources/db/migration/V2__seed_roles_skills.sql` | Roles (`CANDIDATE`, `RECRUITER`, `ADMIN`) and 38 skills with aliases |

The ER diagram is in the [README](../README.md#database-design).

## Design rules

- UUID primary keys for business entities (`users`, `resumes`, `jobs`, `applications`, `interviews`, `notifications`, `refresh_tokens`, ...). `bigint` identity keys for small lookup or high-volume log tables (`roles`, `skills`, `application_status_history`, `audit_logs`, `reported_content`, `match_results`-free logs).
- Timestamps use `timestamptz` and are written by the application.
- Text enums are stored as `varchar` with `CHECK` constraints (for example `jobs.status IN ('DRAFT','PUBLISHED','CLOSED')`), so the domain rules are visible in the schema and easy to migrate.
- JSONB is used only for flexible analysis payloads: `resumes.parsed_data`, `resume_analysis.breakdown`, `resume_analysis.recommendations`, `match_results.matched_skills` / `missing_skills` / `explanation` and `audit_logs.metadata`.
- Every foreign key has an explicit delete rule. Resume-owned data cascades on resume delete; user-owned data is removed explicitly by the service inside one transaction.
- A candidate can apply once per job: `uq_applications_job_candidate (job_id, candidate_id)`.

## Tables

| Table | Key columns | Notes |
| --- | --- | --- |
| `roles` | `id`, `name` unique | Seeded lookup |
| `users` | `id` uuid, `email` unique, `password_hash`, `full_name`, `enabled`, timestamps | `idx_users_email_lower` for case-insensitive login |
| `user_roles` | `user_id`, `role_id` (composite PK) | Many-to-many |
| `candidate_profiles` | `user_id` PK/FK, `headline`, `location`, `bio`, links | One per candidate |
| `recruiter_profiles` | `user_id` PK/FK, `company_name`, `company_website`, `job_title` | One per recruiter |
| `skills` | `id`, `name` unique, `category`, `aliases` | Taxonomy; aliases are pipe-separated (`js|es6` for JavaScript) |
| `resumes` | `id`, `candidate_id`, `file_name`, `storage_key`, `file_size`, `raw_text`, `parsed_data` jsonb, `is_primary`, `consented_at` | `consented_at` proves consent; raw text and parsed data are deleted with the row |
| `jobs` | `id`, `recruiter_id`, `title`, `company`, `description`, `status`, `published_at`, salary fields | Check: `max_salary >= min_salary` when both are set |
| `job_skills` | `job_id`, `skill_id` (composite PK), `weight` 0.1–3.0, `required` | Weighted requirement model |
| `candidate_skills` | `candidate_id`, `skill_id` (composite PK), `source`, `proficiency` | `source` keeps a manual skill from being downgraded by resume extraction |
| `resume_analysis` | `id`, `resume_id`, `job_id` nullable, `ats_score`, `engine`, `breakdown` jsonb, `recommendations` jsonb | Latest row shown in the UI |
| `applications` | `id`, `job_id`, `candidate_id`, `resume_id`, `status`, `match_score`, `cover_letter` | Unique per job and candidate |
| `application_status_history` | `id`, `application_id`, `from_status`, `to_status`, `changed_by`, `note`, `created_at` | Audit of every stage change |
| `match_results` | `id`, `application_id`, `job_id`, `candidate_id`, `engine`, `overall_score`, `skill_score`, `text_score`, `semantic_score`, skill JSONB, `explanation` jsonb, `needs_review` | Versioned matches; newest is used |
| `interviews` | `id`, `application_id`, `scheduled_at`, `duration_minutes`, `mode`, `location_or_link`, `status`, `notes` | Status check `SCHEDULED / COMPLETED / CANCELLED` |
| `interview_questions` | `id`, `candidate_id`, `job_id`, `category`, `question`, `suggested_answer`, `explanation`, `difficulty`, `source` | Practice question bank per candidate |
| `practice_sessions` | `id`, `candidate_id`, `job_id`, `provider`, `self_rating`, `notes` | One row per generated set with feedback |
| `notifications` | `id`, `user_id`, `type`, `title`, `message`, `link`, `read` | Mapped to the `read` column in JPA |
| `refresh_tokens` | `id`, `user_id`, `token_hash` unique, `family_id`, `expires_at`, `revoked`, `replaced_by` | Hash only; rotation and reuse detection |
| `audit_logs` | `id`, `actor_id`, `action`, `entity_type`, `entity_id`, `metadata` jsonb, `ip`, `correlation_id` | No passwords or tokens |
| `reported_content` | `id`, `reporter_id`, `job_id` nullable, `application_id` nullable, `reason`, `status` | Check: exactly one target is set |

## Indexes that matter

| Index | Query it supports |
| --- | --- |
| `idx_jobs_status_published (status, published_at DESC)` | Public job listing sorted by newest |
| `idx_applications_job_status (job_id, status)` | Recruiter pipeline and filtered applicant list |
| `idx_applications_candidate (candidate_id, created_at DESC)` | Candidate application history |
| `idx_match_results_job (job_id, overall_score DESC)` | Applicant list sorted by match score |
| `idx_match_results_application (application_id, created_at DESC)` | Latest match for an application |
| `idx_notifications_user_unread (user_id, read, created_at DESC)` | Unread count and notification list |
| `idx_refresh_tokens_user (user_id, revoked)` | Revoke all sessions on role change or disable |
| `idx_audit_logs_actor (actor_id, created_at DESC)` | Admin audit log filters |

## Transactions and consistency

- Applying and recording the status history happen in one `@Transactional` service call.
- Stage changes lock the application row pessimistically (`PESSIMISTIC_WRITE`) inside the transaction so two updates cannot race, then validate the transition, write history, add a notification and audit entry.
- Interview scheduling changes the application to `INTERVIEW_SCHEDULED`, stores the interview and history in one transaction.
- Refresh-token reuse revokes the whole token family in a `REQUIRES_NEW` transaction so the revocation commits even though the request returns 401.
- Deleting a resume explicitly deletes dependent interviews, status history, match results, applications and analyses before removing the resume row (one transaction). This keeps behaviour identical on PostgreSQL and on H2 tests.

## Running migrations locally

Flyway runs automatically when the backend starts. To run against a fresh database manually:

```bash
createdb -U hiresense hiresense
cd backend
POSTGRES_HOST=localhost POSTGRES_DB=hiresense POSTGRES_USER=hiresense POSTGRES_PASSWORD=... mvn spring-boot:run
# log line: Successfully applied 2 migrations to schema "public"
```

The CI job `Backend with PostgreSQL 16 and Flyway` and the `Docker Compose` job both prove the migrations on PostgreSQL 16, and Hibernate validates the resulting schema against the JPA entities on startup.

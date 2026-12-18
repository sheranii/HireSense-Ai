-- =====================================================================
-- HireSense AI - initial schema (PostgreSQL 15+)
-- =====================================================================

CREATE TABLE roles (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(30) NOT NULL UNIQUE
);

CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email           VARCHAR(255) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    enabled         BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_email UNIQUE (email)
);
CREATE INDEX idx_users_email_lower ON users (lower(email));

CREATE TABLE user_roles (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id BIGINT NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE candidate_profiles (
    user_id           UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    headline          VARCHAR(160),
    location          VARCHAR(120),
    bio               TEXT,
    years_experience  NUMERIC(4,1) CHECK (years_experience >= 0 AND years_experience <= 60),
    phone             VARCHAR(40),
    linkedin_url      VARCHAR(255),
    github_url        VARCHAR(255),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE recruiter_profiles (
    user_id          UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    company_name     VARCHAR(160),
    job_title        VARCHAR(120),
    company_website  VARCHAR(255),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE skills (
    id        BIGSERIAL PRIMARY KEY,
    name      VARCHAR(80) NOT NULL,
    category  VARCHAR(60) NOT NULL,
    aliases   VARCHAR(500) NOT NULL DEFAULT '',
    CONSTRAINT uq_skills_name UNIQUE (name)
);

CREATE TABLE resumes (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    candidate_id   UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    file_name      VARCHAR(255) NOT NULL,
    content_type   VARCHAR(120) NOT NULL,
    file_size      BIGINT NOT NULL,
    storage_key    VARCHAR(255) NOT NULL,
    raw_text       TEXT,
    parsed_data    JSONB,
    is_primary     BOOLEAN NOT NULL DEFAULT FALSE,
    consented_at   TIMESTAMPTZ NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_resumes_candidate ON resumes (candidate_id);

CREATE TABLE jobs (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recruiter_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title            VARCHAR(160) NOT NULL,
    company          VARCHAR(160) NOT NULL,
    description      TEXT NOT NULL,
    responsibilities TEXT,
    location         VARCHAR(120),
    remote           BOOLEAN NOT NULL DEFAULT FALSE,
    employment_type  VARCHAR(30) NOT NULL DEFAULT 'FULL_TIME',
    experience_level VARCHAR(30) NOT NULL DEFAULT 'MID',
    min_salary       INTEGER,
    max_salary       INTEGER,
    currency         VARCHAR(3) NOT NULL DEFAULT 'USD',
    status           VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    published_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_jobs_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED')),
    CONSTRAINT ck_jobs_salary CHECK (min_salary IS NULL OR max_salary IS NULL OR max_salary >= min_salary)
);
CREATE INDEX idx_jobs_recruiter ON jobs (recruiter_id);
CREATE INDEX idx_jobs_status_published ON jobs (status, published_at DESC);

CREATE TABLE job_skills (
    job_id    UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    skill_id  BIGINT NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    weight    NUMERIC(3,2) NOT NULL DEFAULT 1.00 CHECK (weight > 0 AND weight <= 3),
    required  BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (job_id, skill_id)
);
CREATE INDEX idx_job_skills_skill ON job_skills (skill_id);

CREATE TABLE candidate_skills (
    candidate_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    skill_id          BIGINT NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    proficiency       VARCHAR(20) NOT NULL DEFAULT 'INTERMEDIATE',
    years_experience  NUMERIC(3,1),
    source            VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    PRIMARY KEY (candidate_id, skill_id)
);
CREATE INDEX idx_candidate_skills_skill ON candidate_skills (skill_id);

CREATE TABLE resume_analysis (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    resume_id        UUID NOT NULL REFERENCES resumes(id) ON DELETE CASCADE,
    job_id           UUID REFERENCES jobs(id) ON DELETE SET NULL,
    ats_score        INTEGER NOT NULL CHECK (ats_score BETWEEN 0 AND 100),
    breakdown        JSONB NOT NULL,
    recommendations  JSONB NOT NULL DEFAULT '[]',
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_resume_analysis_resume ON resume_analysis (resume_id, created_at DESC);

CREATE TABLE applications (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id         UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    candidate_id   UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    resume_id      UUID NOT NULL REFERENCES resumes(id) ON DELETE CASCADE,
    status         VARCHAR(30) NOT NULL DEFAULT 'APPLIED',
    cover_letter   TEXT,
    match_score    NUMERIC(5,2),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_applications_job_candidate UNIQUE (job_id, candidate_id),
    CONSTRAINT ck_applications_status CHECK (status IN
        ('APPLIED', 'UNDER_REVIEW', 'SHORTLISTED', 'INTERVIEW_SCHEDULED',
         'INTERVIEW_COMPLETED', 'OFFERED', 'REJECTED', 'WITHDRAWN'))
);
CREATE INDEX idx_applications_job_status ON applications (job_id, status);
CREATE INDEX idx_applications_candidate ON applications (candidate_id, created_at DESC);

CREATE TABLE application_status_history (
    id              BIGSERIAL PRIMARY KEY,
    application_id  UUID NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    from_status     VARCHAR(30),
    to_status       VARCHAR(30) NOT NULL,
    changed_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    note            TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_status_history_application ON application_status_history (application_id, created_at);

CREATE TABLE match_results (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id   UUID NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    job_id           UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    candidate_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    overall_score    NUMERIC(5,2) NOT NULL,
    skill_score      NUMERIC(5,2) NOT NULL,
    text_score       NUMERIC(5,2) NOT NULL,
    semantic_score   NUMERIC(5,2),
    matched_skills   JSONB NOT NULL DEFAULT '[]',
    missing_skills   JSONB NOT NULL DEFAULT '[]',
    explanation      JSONB NOT NULL DEFAULT '{}',
    needs_review     BOOLEAN NOT NULL DEFAULT TRUE,
    engine           VARCHAR(30) NOT NULL DEFAULT 'ai-service',
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_match_results_application ON match_results (application_id, created_at DESC);
CREATE INDEX idx_match_results_job ON match_results (job_id, overall_score DESC);

CREATE TABLE interviews (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id    UUID NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    scheduled_by      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    scheduled_at      TIMESTAMPTZ NOT NULL,
    duration_minutes  INTEGER NOT NULL DEFAULT 45 CHECK (duration_minutes BETWEEN 15 AND 240),
    mode              VARCHAR(20) NOT NULL DEFAULT 'VIDEO',
    location_or_link  VARCHAR(500),
    notes             TEXT,
    status            VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_interviews_status CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED'))
);
CREATE INDEX idx_interviews_application ON interviews (application_id, scheduled_at);

CREATE TABLE interview_questions (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    candidate_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    job_id            UUID REFERENCES jobs(id) ON DELETE SET NULL,
    category          VARCHAR(20) NOT NULL,
    question          TEXT NOT NULL,
    suggested_answer  TEXT NOT NULL,
    explanation       TEXT,
    difficulty        VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_interview_questions_candidate ON interview_questions (candidate_id, created_at DESC);

CREATE TABLE practice_sessions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    candidate_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    job_id          UUID REFERENCES jobs(id) ON DELETE SET NULL,
    question_count  INTEGER NOT NULL,
    provider        VARCHAR(30) NOT NULL DEFAULT 'template',
    self_rating     INTEGER CHECK (self_rating BETWEEN 1 AND 5),
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_practice_sessions_candidate ON practice_sessions (candidate_id, created_at DESC);

CREATE TABLE notifications (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title       VARCHAR(160) NOT NULL,
    message     TEXT NOT NULL,
    type        VARCHAR(40) NOT NULL DEFAULT 'INFO',
    link        VARCHAR(255),
    read        BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_notifications_user_unread ON notifications (user_id, read, created_at DESC);

CREATE TABLE refresh_tokens (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash   VARCHAR(64) NOT NULL UNIQUE,
    expires_at   TIMESTAMPTZ NOT NULL,
    revoked      BOOLEAN NOT NULL DEFAULT FALSE,
    replaced_by  UUID REFERENCES refresh_tokens(id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id, revoked);

CREATE TABLE audit_logs (
    id              BIGSERIAL PRIMARY KEY,
    actor_id        UUID REFERENCES users(id) ON DELETE SET NULL,
    action          VARCHAR(80) NOT NULL,
    entity_type     VARCHAR(60),
    entity_id       VARCHAR(64),
    metadata        JSONB NOT NULL DEFAULT '{}',
    ip_address      VARCHAR(64),
    correlation_id  VARCHAR(64),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_logs_created ON audit_logs (created_at DESC);
CREATE INDEX idx_audit_logs_actor ON audit_logs (actor_id, created_at DESC);

CREATE TABLE reported_content (
    id             BIGSERIAL PRIMARY KEY,
    reporter_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    job_id         UUID REFERENCES jobs(id) ON DELETE CASCADE,
    application_id UUID REFERENCES applications(id) ON DELETE CASCADE,
    reason         VARCHAR(80) NOT NULL,
    details        TEXT,
    status         VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_reported_content_status CHECK (status IN ('OPEN', 'DISMISSED', 'ACTIONED')),
    CONSTRAINT ck_reported_target CHECK (job_id IS NOT NULL OR application_id IS NOT NULL)
);

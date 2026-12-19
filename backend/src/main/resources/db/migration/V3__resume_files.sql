-- PostgreSQL-backed resume file storage for hosts with an ephemeral filesystem.
-- Used when STORAGE_BACKEND=database (the production profile default).

CREATE TABLE resume_files (
    storage_key VARCHAR(255) PRIMARY KEY,
    content     BYTEA NOT NULL,
    size_bytes  BIGINT NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

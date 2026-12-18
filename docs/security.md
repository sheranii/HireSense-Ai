# Security, privacy and responsible AI

## Authentication and sessions

- Passwords are hashed with BCrypt. Minimum length is 8 characters with at least one letter and one number.
- Access tokens are short-lived JWTs (15 minutes default, HMAC signature with the algorithm chosen by key length: HS256 for 32–47 bytes, HS384 for 48–63 bytes, HS512 for 64+ bytes, from a Base64 secret of at least 32 bytes).
- Refresh tokens are random values stored only as SHA-256 hashes. Every refresh rotates the token. Presenting a revoked token revokes the whole token family (`TokenFamilyRevoker` commits in a new transaction).
- Disabling an account or changing roles revokes all refresh tokens for that user.
- Login and register are rate limited per IP (`RATE_LIMIT_AUTH_PER_MINUTE`), general API calls have a higher limit (`RATE_LIMIT_API_PER_MINUTE`).
- Every request gets a correlation id that is returned and written to logs and audit entries.

## Authorization

- Role checks use Spring Security `@PreAuthorize` on every controller method.
- Recruiters can only read and change applications and interviews for jobs they own. Other records return 404 to avoid leaking existence.
- Candidates can only read, analyze, download and delete their own resumes.
- Administrators can manage users and reports and read audit logs. They cannot disable themselves or remove the ADMIN role through the API. Administrators cannot change application stages through the UI; interviews can be managed by admins.

## Candidate data and consent

- A resume is only stored and processed when the request includes `consent=true`. The consent time is stored in `resumes.consented_at`.
- A candidate can delete any resume at any time. The API deletes the stored file, extracted text, analyses, match results, interviews, status history and dependent applications, then updates the candidate's resume-derived skills.
- Recruiters see a candidate's resume only through an application the candidate submitted to the recruiter's own job.

## Matching and responsible AI

- Matching excludes protected characteristics. Only job text, job skills, candidate skills, resume text and parsed projects are used. The AI service is stateless and does not train on uploaded data.
- Scores are never used to automatically reject or hire. `needs_review` is always `true`, and both UI and API text state that a human decides.
- Resume text sent to the AI service (and to an optional LLM for interview questions) is wrapped in `<untrusted_resume>` tags. Prompt-injection patterns inside resume text are detected and the text is sanitized/limited. The LLM never receives tool access and its output is only used to draft practice questions.
- The default interview provider is `template`, which needs no external provider or key. An OpenAI-compatible provider is optional and falls back to templates on any error.
- Skill keywords are matched on the server against a seeded taxonomy (38 skills with aliases) and the AI service output is validated before saving.

## ATS score disclaimer

- The ATS compatibility score is an internal estimate built from resume structure, keywords, readability, formatting and job skill alignment. The resume analysis screen states that it is an internal compatibility estimate, not a verified result from a commercial ATS, and not a hiring decision.

## Uploads

- Only PDF and DOCX are accepted, enforced by content type and file extension. Size limit is 5 MB (configurable).
- File names are sanitized. Files are stored outside the database under `STORAGE_PATH` with generated names.
- Uploaded files are served only through an authenticated download endpoint, never from a public static folder.
- nginx and Spring set `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY` and `Referrer-Policy`.

## Audit trail

Audit logs record sign-ins, registrations, resume operations, job changes, stage changes, interview changes, admin actions and reports. Audit entries contain actor, action, entity, small metadata, IP and correlation id, but no passwords or tokens.

## Secrets

- No secret is compiled into the frontend. `VITE_API_BASE_URL` is the only build-time variable and is not sensitive.
- `.env` is git-ignored. `.env.example` contains placeholders only.
- `JWT_SECRET` must be replaced in every real environment (`openssl rand -base64 48`). Compose refuses to start the backend without it.

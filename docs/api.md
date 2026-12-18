# API reference

Base path: `/api/v1`. All responses use one envelope:

```json
{ "success": true, "message": "Signed in", "data": { }, "timestamp": "2026-01-01T00:00:00Z" }
```

Interactive documentation is served by the backend at `/swagger-ui.html` (OpenAPI JSON at `/v3/api-docs`).

## Authentication

| Method | Path | Access | Notes |
| --- | --- | --- | --- |
| POST | `/auth/register` | public | `{fullName, email, password, role: CANDIDATE|RECRUITER, companyName?}`. Password: 8+ chars with a letter and a number. |
| POST | `/auth/login` | public | `{email, password}` returns access token (15 min), refresh token (7 days), user. |
| POST | `/auth/refresh` | public | `{refreshToken}`. Rotates the token. Reuse revokes the whole token family. |
| POST | `/auth/logout` | public | `{refreshToken}` revokes it. |
| GET | `/auth/me` | authenticated | Current user with roles. |

Send `Authorization: Bearer <accessToken>` on protected calls.

## Candidate

| Method | Path | Notes |
| --- | --- | --- |
| GET / PATCH | `/profile` | Profile by role. PATCH updates the user name and role profile. |
| GET / PUT | `/candidates/me/skills` | PUT replaces manual skills `{skills:[{name, proficiency}]}`. |
| GET | `/candidates/me/recommended-jobs` | Published jobs ranked by skill overlap. |
| POST | `/resumes` | Multipart `file` (PDF/DOCX) + `consent=true`. Required consent. |
| GET | `/resumes` | List own resumes with latest ATS score. |
| GET / DELETE | `/resumes/{id}` | Own resume detail (parsed data, latest analysis) or delete (cascades file, text, analyses, history, applications). |
| GET | `/resumes/{id}/download` | Own file. |
| POST | `/resumes/{id}/analyze?jobId=` | Run ATS analysis, optionally against a job. |
| POST | `/resumes/{id}/primary` | Set primary resume. |
| GET | `/jobs` | Public job search: `q, location, remote, level, type, sort=newest|oldest|title, page, size`. |
| GET | `/jobs/{id}` | Published job, or own job for its recruiter. |
| GET | `/jobs/skills/taxonomy` | Skill taxonomy. |
| GET | `/jobs/{jobId}/match-preview` | Match preview with primary resume (no application created). |
| POST | `/applications` | `{jobId, resumeId, coverLetter?}`. |
| GET | `/applications/mine` | Paged own applications. |
| GET | `/applications/{id}` | Detail for owner candidate, owning recruiter or admin (404 otherwise). |
| POST | `/applications/{id}/withdraw` | Only in APPLIED / UNDER_REVIEW. |
| GET | `/applications/{id}/interviews` | Interviews for the application. |
| POST | `/interview-prep/generate` | `{jobId}` generate questions. |
| GET | `/interview-prep/history`, `/interview-prep/questions` | Practice sessions, past questions. |
| PATCH | `/interview-prep/sessions/{id}` | `{selfRating 1-5, notes}`. |
| GET | `/interview-prep/skill-gap?jobId=` | Matched/missing skills, learning path, roadmap, projects. |
| GET | `/dashboard/candidate` | Real metrics from the database. |

## Recruiter

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/jobs/mine` | Own jobs with applicant counts. |
| POST | `/jobs` | Create draft. `{title, company, description(>=40), responsibilities?, location?, remote?, employmentType?, experienceLevel?, minSalary?, maxSalary?, currency, skills:[{name, weight 0.1-3.0, required}]}` |
| PUT | `/jobs/{id}` | Update own job. |
| POST | `/jobs/{id}/publish`, `/jobs/{id}/close` | Status changes for own job. |
| DELETE | `/jobs/{id}` | Draft only. |
| GET | `/recruiter/jobs/{jobId}/applications` | Own job only. `status, q, skill, page, size`. Sorted by match score. |
| GET | `/recruiter/jobs/{jobId}/pipeline` | All applications for the job. |
| GET | `/recruiter/applications/{id}` | Full detail including history and latest match. |
| PATCH | `/recruiter/applications/{id}/status` | `{status, note?}` validated against the stage machine. |
| POST | `/recruiter/applications/{id}/rematch` | Recompute the explainable match. |
| GET | `/recruiter/applications/{id}/match` | Latest match result. |
| POST | `/recruiter/applications/{id}/interviews` | `{scheduledAt ISO, durationMinutes 15-240, mode VIDEO|PHONE|ONSITE, locationOrLink?, notes?}`. Advances SHORTLISTED -> INTERVIEW_SCHEDULED. |
| POST | `/recruiter/interviews/{id}/complete`, `/cancel` | Interview lifecycle. |
| GET | `/interviews` | Interviews visible to the user. |
| GET | `/dashboard/recruiter` | Real funnel, trend, skill and interview data. |

## Shared and administration

| Method | Path | Access | Notes |
| --- | --- | --- | --- |
| GET | `/notifications`, `/notifications/unread-count` | authenticated | Own notifications. |
| POST | `/notifications/{id}/read`, `/notifications/read-all` | authenticated | Mark read. |
| POST | `/reports` | authenticated | Report a job or an application. |
| GET | `/admin/users?role&q&page&size` | ADMIN | User search. |
| PATCH | `/admin/users/{id}/status` | ADMIN | `{enabled}`. Cannot disable self or an admin. |
| PATCH | `/admin/users/{id}/roles` | ADMIN | `{roles[]}`. Revokes refresh tokens. Cannot remove ADMIN. |
| GET | `/admin/audit-logs?action&actorId&page&size` | ADMIN | Audit trail. |
| GET | `/admin/reports?status&page&size`, PATCH `/admin/reports/{id}` | ADMIN | `{status: OPEN|DISMISSED|ACTIONED}`. |
| GET | `/admin/health` | ADMIN | Service, dependency, count and runtime data. |
| GET | `/actuator/health` | public (summary) | Liveness/readiness summarised. |

## Errors

Non-2xx responses use the same envelope with `success: false` and a message. Rate limits return 429. Validation errors return 400 with field messages in `data.fields`. Unauthorized requests return 401/403 without revealing whether another user's record exists (404 is used for records the caller may not see).

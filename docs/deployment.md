# Deployment and operations

## Docker Compose (reference deployment)

1. Copy `.env.example` to `.env`.
2. Set real values for `POSTGRES_PASSWORD` and `JWT_SECRET` (`openssl rand -base64 48`).
3. Set `CORS_ALLOWED_ORIGINS` to the public origin of the frontend, for example `https://hiresense.example.com`.
4. Run `docker compose up --build -d`.

Services and ports:

| Service | Container port | Host port (default) | Health |
| --- | --- | --- | --- |
| frontend (nginx) | 80 | 3000 | nginx serves the SPA; `/api` and `/actuator` proxy to `backend:8080` |
| backend | 8080 | 8080 | `/actuator/health` |
| ai-service | 8000 | 8000 | `/health` |
| postgres | 5432 | 5432 | `pg_isready` |

The backend waits for PostgreSQL to become healthy. The AI service is started before the backend but the backend does not require it to be healthy: every AI call has a timeout and Java fallbacks keep all features working.

Volumes: `pgdata` (database), `resume_storage` (uploaded resumes). Back them up together; a database row in `resumes.storage_key` points to a file in the storage volume.

Startup sequence: PostgreSQL starts, then the backend applies Flyway migrations `V1__init.sql` and `V2__seed_roles_skills.sql`, Hibernate validates the schema, and `DataSeeder` ensures the roles exist and optionally creates demo data when `SEED_DEMO_DATA=true`.

## Verify a deployment

```bash
curl -fsS http://localhost:8080/actuator/health
curl -fsS "http://localhost:8080/api/v1/jobs?size=1"
curl -fsS http://localhost:8000/health
```

Then open the frontend URL, register a candidate and a recruiter, upload a PDF or DOCX resume, publish a job, apply, and review the applicant.

## Environment variables

See [.env.example](../.env.example). Never commit `.env`.

## Production checklist

- [ ] Strong `POSTGRES_PASSWORD` and a unique `JWT_SECRET`
- [ ] `CORS_ALLOWED_ORIGINS` restricted to real origins
- [ ] TLS terminated by a reverse proxy or load balancer in front of the frontend and API
- [ ] `SEED_DEMO_DATA=false`
- [ ] `POSTGRES_PORT`, `BACKEND_PORT` and `AI_SERVICE_PORT` not exposed publicly; publish only the frontend through the proxy
- [ ] Regular backups of the PostgreSQL volume and resume storage volume
- [ ] Log collection for backend and AI service (both log to stdout)
- [ ] `AI_PROVIDER=template` unless an external provider is desired and its key is set only on the AI service
- [ ] Rate limits reviewed for expected traffic (`RATE_LIMIT_AUTH_PER_MINUTE`, `RATE_LIMIT_API_PER_MINUTE`)

## Scaling notes

- The backend is stateless except for in-memory rate limiting and local resume files. For more than one backend instance, replace the rate limiter store with Redis and move resume storage to shared object storage, or keep a single backend instance behind the proxy.
- The AI service is stateless and can be scaled horizontally.
- Flyway runs on backend start and is safe with a single starting instance; for multiple replicas, run migrations as a separate step first.

## Managed hosting options and free-tier limits

Checked December 2026. None of these providers was used for this repository yet: no account, payment method or API token for a hosting provider was available during development, and the project rules forbid entering billing details without approval. There is therefore **no live demo URL** at this time. Do not claim the project is deployed.

Options that need no payment card (limits from provider documentation, December 2026):

| Provider | Free limits | Fit for HireSense AI |
| --- | --- | --- |
| Railway Free | 1 project, up to 3 services, 1 vCPU and 0.5 GB RAM each, 1 volume 0.5 GB, $5 usage per month, services sleep after idle | Fits backend + AI service + managed PostgreSQL, but not the fourth nginx container. The frontend can move to a static host. |
| Render Free | Web service 512 MB RAM, 0.1 CPU, 750 instance hours per month, sleeps after 15 minutes; free PostgreSQL expires 30 days after creation | Backend + managed PostgreSQL can run, AI service must fit in another service; database expiry needs a different Postgres host. |
| Koyeb Free | 512 MB, 0.1 vCPU web service | New accounts may need a paid plan first; not suitable as the only host. |
| Neon Free | PostgreSQL 1 GB per project, 100 CU-hours per month, suspends after 5 minutes idle | Good free database for the backend; requires `SPRING_DATASOURCE_URL`. |
| Cloudflare Pages / Netlify / Vercel | Static frontend hosting | Good host for the `frontend/dist` build; set `VITE_API_BASE_URL` to the public backend URL and add it to `CORS_ALLOWED_ORIGINS`. |

Practical free architecture when an account is available:

1. Static frontend on Cloudflare Pages or Netlify (build `frontend`, output `dist`, env `VITE_API_BASE_URL=https://<backend-host>/api/v1`).
2. Backend, AI service and managed PostgreSQL on Railway (three services, one project) or backend + PostgreSQL on Render with the AI service on Railway.
3. Set `JWT_SECRET`, `POSTGRES_*`, `CORS_ALLOWED_ORIGINS=https://<frontend-host>`, `AI_SERVICE_URL`, `STORAGE_PATH` and `SEED_DEMO_DATA=false`.
4. Resume file storage is a local volume: on ephemeral hosts like Render without a disk, uploaded files disappear on redeploy. For a real deployment either attach a persistent volume or move `ResumeStorageService` to S3-compatible object storage.

Blockers to a one-click free deployment of the full Compose stack:

- No free PaaS allows four always-on containers with a persistent volume and managed PostgreSQL in one project without sleeping or expiry.
- The Spring Boot backend with HikariCP, Flyway and PDFBox/POI fits in 512 MB but has little headroom for uploads; 1 GB is safer.
- Free PostgreSQL on Render expires after 30 days; Railway Free pauses when the monthly usage is spent.
- Resume storage is not durable on hosts without a disk.

## CI

`.github/workflows/ci.yml` has five jobs:

1. `backend` — `mvn test` on H2 (19 tests).
2. `backend-postgres` — packages the jar, starts it against a PostgreSQL 16 service container with demo data, waits for `/actuator/health` and calls the public jobs API. This proves Flyway migrations, schema validation and seeding against PostgreSQL on every push.
3. `ai-service` — installs requirements and runs `pytest -q` (22 tests). `ai-service/pytest.ini` sets the import path.
4. `frontend` — `bun install --frozen-lockfile`, `bun run build` (TypeScript + Vite) and `bun run test` (Vitest, 10 tests).
5. `docker-e2e` — validates `docker-compose.yml`, builds all three images, starts the full stack with PostgreSQL, waits for the AI, backend and frontend health endpoints, checks the public jobs API, then runs the Playwright browser suite (`frontend/e2e`) against `http://127.0.0.1:3000`. The seven tests cover registration, job publishing, consent-gated resume upload and analysis, applying, recruiter stage changes, interview scheduling, interview preparation, admin access and resume deletion with real clicks and keyboard input.

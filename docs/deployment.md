# Deployment and operations

## Docker Compose (reference deployment)

1. Copy `.env.example` to `.env`.
2. Set real values for `POSTGRES_PASSWORD` and `JWT_SECRET` (`openssl rand -base64 48`).
3. Set `CORS_ALLOWED_ORIGINS` to the public origin of the frontend, for example `https://hiresense.example.com`.
4. Run `docker compose up --build -d`.

Services and ports:

| Service | Container port | Host port (default) | Health |
| --- | --- | --- | --- |
| frontend (nginx) | 80 | 3000 | nginx serves the SPA; `/api` proxies to `backend:8080` |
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
- [ ] `POSTGRES_PORT` and `BACKEND_PORT` and `AI_SERVICE_PORT` not exposed publicly; publish only the frontend through the proxy
- [ ] Regular backups of the PostgreSQL volume and resume storage volume
- [ ] Log collection for backend and AI service (both log to stdout)
- [ ] `AI_PROVIDER=template` unless an external provider is desired and its key is set only on the AI service
- [ ] Rate limits reviewed for expected traffic (`RATE_LIMIT_AUTH_PER_MINUTE`, `RATE_LIMIT_API_PER_MINUTE`)

## Scaling notes

- The backend is stateless except for in-memory rate limiting and local resume files. For more than one backend instance, replace the rate limiter store with Redis and move resume storage to shared object storage, or keep a single backend instance behind the proxy.
- The AI service is stateless and can be scaled horizontally.
- Flyway runs on backend start and is safe with a single starting instance; for multiple replicas, run migrations as a separate step first.

## Hosting options

Any host that can run Docker Compose works (a small VPS, a PaaS that accepts a Compose file, or a Kubernetes cluster later). A managed PostgreSQL can replace the `postgres` service by setting `SPRING_DATASOURCE_URL`, `POSTGRES_USER` and `POSTGRES_PASSWORD` and removing the `postgres` service and its dependency.

## CI

`.github/workflows/ci.yml` has five jobs:

1. `backend` — `mvn test` on H2.
2. `backend-postgres` — packages the jar, starts it against a PostgreSQL 16 service container, waits for `/actuator/health` and calls the public jobs API. This proves Flyway migrations and Hibernate schema validation against PostgreSQL on every push.
3. `ai-service` — installs requirements and runs `pytest -q`.
4. `frontend` — `bun install --frozen-lockfile`, `bun run build`, `bun run test`.
5. `docker` — validates `docker-compose.yml` and builds all three images.

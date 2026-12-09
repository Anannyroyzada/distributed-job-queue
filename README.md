# Distributed Job Queue & Workflow Engine

A Spring Boot job queue backed by PostgreSQL, with Flyway-managed schema, retry handling, and a dead-letter queue (DLQ). Includes a lightweight operations dashboard served with Thymeleaf.

![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.2-brightgreen)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue)
![Flyway](https://img.shields.io/badge/Flyway-9-red)

## Features

- **Job submission** with type, payload, max retries, and optional idempotency key
- **Batch claiming** by worker ID
- **Visibility timeout** field per job (seconds a worker may hold a job)
- **Retries with max-retry cap** — failed jobs return to `PENDING` until the limit is reached
- **Dead-letter queue** — exhausted jobs land in `DLQ` instead of being lost
- **Status tracking** — `PENDING`, `CLAIMED`, `COMPLETED`, `DLQ`
- **REST API** plus a **live dashboard** with counts, a job table, and a submit form
- **Flyway migrations** so the schema is reproducible
- **Docker Compose** for a one-command PostgreSQL instance

## Quick start

### 1. Start PostgreSQL

```bash
docker compose up -d
```

This starts PostgreSQL 16 on host port **5434** (database `jobqueue_db`, user/password `jobqueue`).

> Port 5434 is used instead of 5432 because a locally installed PostgreSQL commonly occupies 5432. Change the mapping in `docker-compose.yml` and `spring.datasource.url` together if you prefer another port.

### 2. Run the application

```bash
mvn spring-boot:run
```

The app listens on **http://localhost:8095** and Flyway creates the schema automatically.

- Dashboard: <http://localhost:8095/dashboard>
- Health: <http://localhost:8095/health>

### 3. Build a jar (optional)

```bash
mvn clean package
java -jar target/job-queue-engine-1.0.0-SNAPSHOT.jar
```

## API

| Method | Path | Description |
| --- | --- | --- |
| `POST` | `/api/jobs?type=email&payload=to=a@b.com` | Submit a job (`idempotencyKey`, `maxRetries` optional) |
| `GET` | `/api/jobs` | List jobs; filter with `?status=PENDING` |
| `GET` | `/api/jobs/{id}` | Fetch a single job |
| `POST` | `/api/jobs/claim/{workerId}?batchSize=10&visibilityTimeout=300` | Claim pending jobs for a worker |
| `POST` | `/api/jobs/{id}/complete` | Mark a claimed job completed |
| `POST` | `/api/jobs/{id}/fail?errorMessage=boom` | Fail a job; retries or moves it to the DLQ |
| `GET` | `/api/status` | Aggregate counts by status |
| `GET` | `/health` | Liveness probe |

### Example session

```bash
# submit
curl -X POST "http://localhost:8095/api/jobs?type=email&payload=to=a@b.com&maxRetries=3"

# claim
curl -X POST "http://localhost:8095/api/jobs/claim/worker-1?batchSize=1&visibilityTimeout=60"

# complete (using the job id from the claim response)
curl -X POST "http://localhost:8095/api/jobs/1/complete"

# fail — repeat until maxRetries is exceeded and the job moves to DLQ
curl -X POST "http://localhost:8095/api/jobs/2/fail?errorMessage=boom"

# inspect
curl "http://localhost:8095/api/status"
```

## Data model

Table `jobs` (see `src/main/resources/flyway/V1__Initial_schema.sql`):

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `BIGSERIAL` | Primary key |
| `type` | `VARCHAR(100)` | Handler key, e.g. `email`, `compute` |
| `payload` | `TEXT` | Free-form job payload |
| `status` | `VARCHAR(50)` | `PENDING` / `CLAIMED` / `COMPLETED` / `DLQ` |
| `created_at` | `TIMESTAMP` | Defaults to `NOW()` |
| `scheduled_at` | `TIMESTAMP` | Optional scheduling time |
| `started_at` / `completed_at` | `TIMESTAMP` | Lifecycle timestamps |
| `worker_id` | `VARCHAR(100)` | Set while claimed |
| `visibility_timeout` | `INTEGER` | Seconds a claim stays valid |
| `retry_count` / `max_retries` | `INTEGER` | Retry bookkeeping |
| `idempotency_key` | `VARCHAR(255)` | Optional, partially indexed |
| `error_message` | `TEXT` | Last failure reason |
| `tags` | `TEXT` | Free-form metadata |

Indexes cover `status`, `scheduled_at`, `worker_id`, and non-null `idempotency_key`.

## Project layout

```
src/main/java/com/jobqueue
├── JobQueueApplication.java      # Spring Boot entry point
├── WebController.java            # /, /dashboard, /health, /api/status
└── jobqueue
    ├── Job.java                  # JPA entity
    ├── JobController.java        # REST API
    ├── JobRepository.java        # Spring Data JPA repository
    └── JobService.java           # claim / complete / fail / retry logic

src/main/resources
├── application.properties
├── flyway/V1__Initial_schema.sql
└── templates/dashboard.html      # Operations dashboard
```

## Configuration

Key properties in `src/main/resources/application.properties`:

```properties
spring.datasource.url=jdbc:postgresql://localhost:5434/jobqueue_db
spring.datasource.username=jobqueue
spring.datasource.password=jobqueue
server.port=8095
```

Override with environment variables or Spring profiles, e.g.:

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5434/jobqueue_db mvn spring-boot:run
```

## Roadmap

Implemented today: submission, claiming, completion, retries, DLQ, dashboard, migrations.

Planned hardening (scaffolding for Testcontainers is already in `pom.xml`):

- Atomic claim via `SELECT ... FOR UPDATE SKIP LOCKED` instead of in-memory filtering
- Virtual-thread worker pool and scheduled dispatcher
- Visibility-timeout recovery for abandoned claims and heartbeats
- Exponential backoff with jitter between retries
- Idempotency-key uniqueness enforcement at the database level
- Testcontainers integration tests and CI workflow
- Authentication for the API and dashboard

## License

MIT

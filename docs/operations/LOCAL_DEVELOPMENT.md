# Local Development

**Last updated:** 2026-12-15

## Prerequisites

| Tool | Version |
|---|---|
| Java | **21** (required for backend) |
| Node.js | 20+ |
| Docker | For PostgreSQL and Redis |
| Git | 2.x |

## 1. Clone and configure

```bash
git clone https://github.com/mersh01/AquaSense.git
cd AquaSense
cp .env.example .env
```

Adjust `.env` if ports conflict. Default app DB password matches `infrastructure/docker/postgres/init/01-roles.sql` (**development only**).

## 2. Start infrastructure

```bash
docker compose up -d postgres redis
```

## 3. Backend

```bash
cd apps/backend
./mvnw spring-boot:run
```

Verify:

- `GET http://localhost:8080/actuator/health`
- `GET http://localhost:8080/api/v1/platform/info`

## 4. Web

```bash
cd apps/web
npm install
npm run dev
```

Open `http://localhost:3000` — the home page displays backend connectivity status.

## 5. Tests

```bash
cd apps/backend && ./mvnw test
cd apps/web && npm run lint && npm run typecheck && npm run build
```

## Troubleshooting

| Issue | Action |
|---|---|
| Flyway validation errors | Ensure Postgres is running and credentials match `.env` |
| JDK version error | Install JDK 21 and set `JAVA_HOME` |
| Web cannot reach API | Set `NEXT_PUBLIC_API_BASE_URL` and check CORS origins in backend `application.yml` |
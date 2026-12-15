# AquaSense Implementation Plan

**Last updated:** 2026-12-15

## Current focus

| Phase | Status | Notes |
|---|---|---|
| 0 — Discovery | In progress | Documentation read; RTM and ADRs created; hardware still unverified |
| 1 — Foundation | In progress | Backend, web, Compose, CI scaffolding |

## Phase 1 — Architecture and project foundation

### Backend (`apps/backend`)

| Task | Status | Acceptance |
|---|---|---|
| Java 21 + Spring Boot 3.4 + Maven wrapper | Done | `pom.xml` pins approved stack |
| Spring Modulith module bootstrap (`platform`) | Done | Architecture verification test present |
| Flyway `V001__foundation.sql` | Done | Extensions baseline; business schema in Phase 2 |
| RFC 9457 `ProblemDetail` handling | Done | Global exception handler |
| OpenAPI (springdoc) | Done | `/api/v1/openapi`, Swagger UI |
| Spring Security baseline | Done | Public health/platform info; other routes authenticated |
| Testcontainers JDBC profile `test` | Done | Context + API tests |

### Web (`apps/web`)

| Task | Status | Acceptance |
|---|---|---|
| Next.js + TypeScript + Tailwind | Done | Production build passes |
| App shell (minimal) | Done | Header + content region |
| API client + platform info page | Done | Calls `GET /api/v1/platform/info` |
| shadcn/ui design system | Deferred | Phase 1 exit — add in early Phase 2 UI work |
| TanStack Query | Deferred | Introduce with authenticated data fetching (Phase 3+) |

### Infrastructure

| Task | Status | Acceptance |
|---|---|---|
| `compose.yaml` — PostgreSQL (PostGIS) + Redis | Done | Health checks defined |
| DB init role `aquasense_app` | Done | Dev-only password in init script |
| `.env.example` | Done | No secrets committed |
| Keycloak in Compose | Deferred | Phase 3 |
| Local dev guide (`docs/operations/LOCAL_DEVELOPMENT.md`) | Done | See operations doc |

### CI (`.github/workflows/ci.yml`)

| Task | Status | Acceptance |
|---|---|---|
| Backend compile + test (Java 21) | Done | Workflow defined |
| Web lint, typecheck, build | Done | Workflow defined |
| Flyway migration validation | Deferred | Add against ephemeral Postgres service |

## Phase 2 preview (next)

1. Flyway migrations: `tenants`, `tenant_settings`, organization tables per `DATABASE_DESIGN.md`.
2. Tenant context + RLS per ADR-0003.
3. Organization module APIs and hierarchy validation.
4. Tenant isolation integration tests (NFR-04).

## Stakeholder approval required

See `OPEN_QUESTIONS.md` for decisions blocking later phases (hardware protocol, tenant commercial model, tariff/tax policy, data residency).
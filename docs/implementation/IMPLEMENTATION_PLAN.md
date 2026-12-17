# AquaSense Implementation Plan

**Last updated:** 2026-12-17

## Current focus

| Phase | Status | Notes |
|---|---|---|
| 0 — Discovery | Complete | RTM, ADRs, open questions; hardware still unverified (OQ-01) |
| 1 — Foundation | Complete | Backend, web, Compose, CI |
| 2 — Tenancy & organization | Mostly complete | Hierarchy tests, web CRUD, tenant lifecycle audit |
| 3 — Identity & authorization | Started | Keycloak Compose, OIDC JWT profile on backend |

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

## Phase 2 — Multi-tenancy and organization

| Task | Status | Acceptance |
|---|---|---|
| Flyway `V002` tenants / settings / organization schema | Done | Hibernate validate; migrations apply on embedded PG |
| Flyway `V003` RLS policies | Done | Policies on tenant-owned tables |
| Platform tenant APIs | Done | `PlatformTenantControllerTest` |
| Tenant settings APIs + defaults on create | Done | `TenantSettingsControllerTest` |
| Organization level/unit APIs + move/hierarchy | Done | Manual + isolation tests |
| Tenant context filter + DB `app.tenant_id` | Done | `TenantIsolationIntegrationTest` |
| Tenant isolation negative tests (NFR-04 partial) | Done | Two-tenant cross-access denied |
| KI-06 RLS under `aquasense_app` | In progress | `OrganizationRowLevelSecurityIntegrationTest` (billing, tariffs, telemetry corrections, payments, inventory, GIS, audit, files) |
| Web organization selector + read-only admin page | Done | `/admin/organization`, `OrganizationSelector` |
| Web forms for level/unit CRUD | Done | `/admin/organization` |
| Organization hierarchy integration tests | Done | `OrganizationHierarchyIntegrationTest` |
| FR-CUS-007 customer import | In progress | JSON + CSV (`POST .../import/csv`) APIs; `/admin/customers` JSON + CSV upload; validation + duplicate reports |
| FR-TEN-002 suspend audit workflow | In progress | Audit; billing recovery while suspended; optional lifecycle maker-checker (`V062`) |
| FR-TEN-004 tenant data export | In progress | Platform JSON export v38 (org rules + payment reconciliation collections); v36 `recordCounts` CRM/org; `TENANT_DATA_EXPORT.md`; deletion/retention configure-later (OQ-06) |
| FR-TEN-005 workload quotas | In progress | Near-limit % tenant setting (`V064`); platform caps + enforcement |
| FR-TEN-005 tenant workload quotas | In progress | Platform caps; usage + NEAR_LIMIT/AT_LIMIT health on workload APIs; create-path enforcement |
| Flyway validate in CI | Done | `flyway:validate` job |

## Phase 3 — Identity (started)

| Task | Status | Acceptance |
|---|---|---|
| Keycloak in Docker Compose | Done | `compose.yaml`, realm import |
| OAuth2 resource server profile | Done | `application-oidc.yml`, `OidcSecurityConfig` |
| Web OIDC login | In progress | Auth.js + Keycloak provider; `/admin` middleware; API bearer via `backend-auth.ts`; E2E tenant session UX partial |
| Users + tenant memberships (`V005`) | Done | `TenantMembershipAccessIntegrationTest` |
| `GET /api/v1/users/me` | Done | Profile linked to IdP subject |
| Platform membership grant API | Done | `PlatformTenantMembershipControllerTest` |
| Roles / permissions APIs | Done | `RoleController` CRUD + permission replace; `RolePermissionIntegrationTest`, `UserRoleAssignmentController` |

## Stakeholder approval required

See `OPEN_QUESTIONS.md` for decisions blocking later phases (hardware protocol, tenant commercial model, tariff/tax policy, data residency).
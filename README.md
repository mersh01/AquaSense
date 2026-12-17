# AquaSense

### Smart Water Management ERP & IoT Platform

![Status](https://img.shields.io/badge/Status-Active%20Development-orange)
![Tests](https://img.shields.io/badge/Backend%20tests-200%20passing-brightgreen)
![Architecture](https://img.shields.io/badge/Architecture-Modular%20Monolith-blue)
![Deployment](https://img.shields.io/badge/Deployment-Multi--Tenant%20SaaS-teal)
![Target](https://img.shields.io/badge/Target-National%20Scale-green)

## Overview

AquaSense is a proposed centralized, multi-tenant smart water management ERP designed to connect smart water meters with utility business operations through a unified digital platform.

The project aims to help water utilities improve operational efficiency, monitor consumption, reduce non-revenue water (NRW), automate billing, manage infrastructure, and deliver better customer services.

AquaSense is designed for national-scale deployment, supporting independent water utilities, configurable organizational hierarchies, and explicitly authorized aggregate reporting across utilities.

## Project Status

**Current focus: Phases 5–9 — partial vertical slices across the modular monolith (not production-complete).**

This is a **real implementation in progress**, not a specification-only repo. The monorepo ships a Spring Modulith backend (Flyway migrations, tenant RLS, REST APIs), a Next.js admin/portal web app, Docker Compose (PostgreSQL, Redis, optional MinIO), and GitHub Actions CI.

| Area | Status (summary) |
| --- | --- |
| Platform & tenancy | **Partial** — tenants, org hierarchy, quotas, workload, platform export (**format v17**), suspension |
| Identity & authorization | **Partial** — memberships, dynamic roles/permissions, org scope; web OIDC + Keycloak **in progress** |
| Customers & connections | **Partial** — CRUD, status history, batch JSON import |
| Devices & telemetry | **Partial** — registry, install, HTTP ingest + simulator, validation, replay; **MQTT bridge deferred** (OQ-01/OQ-02) |
| Billing & payments | **Partial** — periods, tariffs (linear/tiered), invoices, adjustments, bulk issue, manual payments, refunds, ledger, reconciliation; live gateways **configure later** (OQ-07) |
| Inventory & maintenance | **Partial** — stock, serials, work orders, evidence, preventive schedules |
| GIS, support, portal | **Partial** — map assets/sync, tickets/SLA, customer portal self-service |
| Reporting & audit | **Partial** — operational indicators, national reporting opt-in, immutable audit + CSV export |
| NRW / distribution / Flutter mobile | **Not started** (software-only backlog) |

**Verification (2026-12-17):** `./mvnw test` in `apps/backend` — **200** tests (JDK 21). Web `npm run typecheck` passes.

Authoritative tracking: [`docs/implementation/IMPLEMENTATION_STATUS.md`](docs/implementation/IMPLEMENTATION_STATUS.md), [`REQUIREMENTS_TRACEABILITY.md`](docs/implementation/REQUIREMENTS_TRACEABILITY.md), [`TEST_REPORT.md`](docs/implementation/TEST_REPORT.md). Open hardware/payment/legal items: [`OPEN_QUESTIONS.md`](docs/implementation/OPEN_QUESTIONS.md). IoT HTTP path and simulator: [`docs/integration/IOT_PROTOCOL.md`](docs/integration/IOT_PROTOCOL.md).

## For collaborators

1. Read [**AGENTS.md**](AGENTS.md) before changing code (mandatory for humans and AI tools).
2. Review [**dev-guide.md**](dev-guide.md) and [**IMPLEMENTATION_ROADMAP.md**](IMPLEMENTATION_ROADMAP.md) for scope and phases.
3. Check **implementation status** and RTM before picking work — avoid duplicating existing APIs or UI.
4. Run **backend tests** after backend changes; run **web typecheck** after frontend changes.
5. Enforce **tenant isolation** and **backend authorization** in every feature; do not trust UI-only permission checks.
6. Do not commit secrets, `.env`, or production credentials. Use `.env.example` as a template.

Questions that need product/hardware/legal input are listed in **OPEN_QUESTIONS**; they defer **configuration**, not finishing testable code in-repo.

## Project Objectives

- Digitize and centralize water utility operations.
- Integrate smart meters and reliable consumption monitoring.
- Improve water distribution visibility and NRW analysis.
- Automate accurate, auditable billing and payment workflows.
- Support configurable organizational structures and dynamic access control.
- Enable field technicians to manage installations and maintenance.
- Provide actionable analytics and authorized national-level reporting.
- Establish a secure, scalable and maintainable SaaS platform.

## Module roadmap vs repository

Capabilities below match the SRS; **implementation depth varies**. See RTM for requirement-level status (`VERIFIED`, `PARTIAL`, `IN_PROGRESS`, `NOT_STARTED`).

| Domain | In repo today | Gap / next |
| --- | --- | --- |
| Platform administration | Tenant CRUD, quotas, export, lifecycle approvals | Offboarding deletion/retention (OQ-06) |
| Organization management | Configurable levels/units, scope in APIs | Deeper transfer/workflow |
| Identity and authorization | Roles, permissions, memberships, ABAC helpers | Full OIDC E2E on web |
| Customer management | Customers, accounts, connections, import API/UI | CSV import, approval workflows |
| Device management | Models, registry, install, credentials | Field command MQTT path (OQ-01) |
| IoT and metering | HTTP ingest, simulator, failures, replay | EMQX production bridge (OQ-02) |
| Consumption management | Intervals, anomalies, manual readings, corrections | Full estimation catalog |
| Water distribution | — | **Not started** |
| Non-Revenue Water | — | **Not started** |
| Billing | Periods, tariffs, issue/cancel/rebill, adjustments, bulk jobs | Customer class tariffs, subsidies (OQ-04) |
| Payments and finance | Manual, sandbox callback, refunds, ledger, statements | Live providers (OQ-07) |
| Inventory | Items, locations, movements, serials, stock counts | Full procurement |
| Maintenance | Requests, WOs, assignment, evidence, preventive | Flutter technician app |
| GIS | Assets, boundaries, map features, location sync | PostGIS in Compose/CI (KI-09) |
| Customer service | Tickets, SLA, links; portal tickets | Notifications breadth |
| Analytics and reporting | Tenant indicators, national aggregates (opt-in) | NRW/advanced analytics |
| Audit and workflow | Immutable audit, exports, maker-checker on sensitive ops | Workflow engine breadth |

## Proposed System Architecture

AquaSense adopts a modular monolith for core ERP operations with a separately deployable IoT ingestion component. This approach prioritizes clear domain boundaries, reliable business transactions and incremental scalability without unnecessary microservice complexity.

```mermaid
flowchart TD
    W[Web Portal] --> G[API Gateway / Ingress]
    M[Mobile Applications] --> G
    G --> ERP[Spring Boot ERP - Modular Monolith]
    W -. Authentication .-> K[Keycloak]
    M -. Authentication .-> K
    ERP --> K
    ERP --> DB[(PostgreSQL / PostGIS)]
    ERP --> R[(Redis)]
    ERP --> S[Object Storage]
    D[Smart Water Meters] --> B[Device Protocol / MQTT Broker]
    B --> I[IoT Ingestion Service]
    I --> E[Durable Event Processing]
    E --> ERP
    ERP --> O[Monitoring and Observability]
    I --> O
```

The diagram represents the **target** production topology. **Today:** the ERP modular monolith and HTTP telemetry path run in development and CI; Kafka/EMQX are provisioned in compose where needed but field MQTT depends on OQ-01/OQ-02.

## Proposed Technology Stack

| Layer | Technology |
| --- | --- |
| Backend | Java 21 LTS, Spring Boot, Spring Modulith, Maven |
| Web frontend | Next.js, React, TypeScript, Tailwind CSS, shadcn/ui |
| Frontend data management | TanStack Query, TanStack Table |
| Mobile | Flutter |
| Database | PostgreSQL, PostGIS |
| Time-series storage | PostgreSQL partitioning; TimescaleDB evaluation |
| Database migrations | Flyway |
| Identity | Keycloak, OAuth 2.0, OpenID Connect |
| Security | Spring Security, RBAC + ABAC |
| IoT | MQTT and EMQX, subject to hardware compatibility |
| Event processing | Spring Modulith events; Apache Kafka when justified |
| Caching | Redis |
| Object storage | MinIO / S3-compatible storage |
| API documentation | OpenAPI |
| Infrastructure | Docker Compose; Kubernetes when justified |
| Observability | Prometheus, Grafana, OpenTelemetry |
| Testing | JUnit, Testcontainers, Playwright, k6 |

Baseline versions are pinned in `apps/backend/pom.xml` and `apps/web/package.json` (see **ADR-0002** for Spring Boot line). Validate upgrades against Modulith tests before bumping majors.

## Multi-Tenancy and Security

AquaSense is designed around independent tenant security boundaries. Each tenant can configure its own organizational structure, roles, permissions and operational settings.

- Tenant-aware data access and database constraints.
- Configurable parent-child organizational hierarchy.
- Dynamic role-based and attribute-based authorization.
- Backend enforcement of tenant, organization and resource scope.
- Explicit authorization for cross-tenant reporting.
- Secure device identities and validated telemetry.
- Auditable financial transactions and operational changes.
- Encryption, secrets management, monitoring and recovery controls.

See [SECURITY.md](SECURITY.md) for detailed requirements.

## Project Documentation

The repository is documentation-first. Read the specifications before implementing any feature.

| Document | Purpose |
| --- | --- |
| [srs.md](srs.md) | Software requirements, business rules and acceptance criteria |
| [ARCHITECTURE.md](ARCHITECTURE.md) | System architecture, module boundaries and technology decisions |
| [DATABASE_DESIGN.md](DATABASE_DESIGN.md) | Data models, relationships, integrity and tenant isolation |
| [API_STANDARDS.md](API_STANDARDS.md) | REST APIs, integration contracts and API conventions |
| [SECURITY.md](SECURITY.md) | Security architecture and mandatory security controls |
| [IMPLEMENTATION_ROADMAP.md](IMPLEMENTATION_ROADMAP.md) | Implementation phases, dependencies and exit criteria |
| [dev-guide.md](dev-guide.md) | Development conventions, testing and engineering practices |
| [AGENTS.md](AGENTS.md) | Instructions for AI coding agents and repository workflows |
| [docs/implementation/](docs/implementation/) | Live status, RTM, test reports, known issues, open questions |

## Current Repository Structure

```text
AquaSense/
├── apps/
│   ├── backend/                 # Spring Modulith ERP API
│   └── web/                     # Next.js operations portal (foundation)
├── infrastructure/docker/       # Postgres init scripts
├── docs/
│   ├── adr/                     # Architecture decision records
│   ├── implementation/        # Status, RTM, test reports
│   ├── integration/             # IoT HTTP/simulator; tenant export contract
│   └── operations/              # Local development guide
├── scripts/                     # RTM generator
├── compose.yaml
├── .env.example
└── (root specification *.md)
```

See `docs/operations/LOCAL_DEVELOPMENT.md` for build and run instructions.

## Getting Started

Clone the repository:

```bash
git clone https://github.com/mersh01/AquaSense.git
cd AquaSense
```

Start by reviewing `srs.md`, `ARCHITECTURE.md`, `SECURITY.md`, `dev-guide.md`, `IMPLEMENTATION_ROADMAP.md`, and [`docs/implementation/IMPLEMENTATION_STATUS.md`](docs/implementation/IMPLEMENTATION_STATUS.md). AI coding agents must follow `AGENTS.md`.

**Backend tests (required for API changes):** `cd apps/backend && ./mvnw test` (Java 21)  
**Backend run:** `./mvnw spring-boot:run`  
**Web:** `cd apps/web && npm install && npm run dev` — `npm run typecheck` for TS checks  
**Infrastructure:** `docker compose up -d postgres redis` (see `.env.example`)

Full steps: [`docs/operations/LOCAL_DEVELOPMENT.md`](docs/operations/LOCAL_DEVELOPMENT.md).

## Implementation Roadmap

| Phase | Scope |
| --- | --- |
| 0 | Requirements and hardware discovery |
| 1 | Project foundation and development infrastructure |
| 2 | Multi-tenancy and organization hierarchy |
| 3 | Identity and authorization |
| 4 | Customer accounts and service connections |
| 5 | Device lifecycle management |
| 6 | IoT telemetry ingestion |
| 7 | Consumption and alerts |
| 8 | Tariffs and billing |
| 9 | Payments and finance |
| 10 | Inventory and maintenance |
| 11 | GIS and analytics |
| 12 | Customer and technician mobile experiences |
| 13 | Production readiness |
| 14 | Pilot deployment and national rollout |

The initial MVP aims to establish an end-to-end workflow from tenant onboarding and customer registration through real meter readings, validated consumption and invoice generation.

See [IMPLEMENTATION_ROADMAP.md](IMPLEMENTATION_ROADMAP.md) for detailed deliverables and acceptance gates.

## Development Principles

- Follow the approved requirements and module boundaries.
- Keep business logic separate from API and persistence infrastructure.
- Enforce tenant isolation and authorization on the backend.
- Use version-controlled database migrations and documented API contracts.
- Build reusable frontend components and shared infrastructure.
- Test business rules, security boundaries and integration behavior.
- Preserve historical readings and financial records.
- Avoid hardcoded secrets, mock production data and premature complexity.
- Document architectural decisions and report actual verification results.

## Contributing

Open a branch from `main`, keep changes focused, and match existing module boundaries (Spring Modulith). Update `docs/implementation/` when you complete or materially advance a requirement (status, RTM, tests). Discuss architectural changes before large refactors.

Pull requests should include: what requirement IDs you address, tests you ran (**with results**), and any new migrations or API contracts. Do not commit credentials, customer data, or production secrets.

Use **issues or discussions** on GitHub to coordinate parallel work if you are unsure what is already in progress.

## License

A license has not been confirmed for this repository. Public visibility does not itself grant permission to reuse or redistribute the project. Licensing terms should be established by the repository owner.

---

**AquaSense — Connecting smart water infrastructure with intelligent utility management.**

# AquaSense

### Smart Water Management ERP & IoT Platform

![Status](https://img.shields.io/badge/Status-Foundation%20In%20Progress-yellow)
![Architecture](https://img.shields.io/badge/Architecture-Modular%20Monolith-blue)
![Deployment](https://img.shields.io/badge/Deployment-Multi--Tenant%20SaaS-teal)
![Target](https://img.shields.io/badge/Target-National%20Scale-green)

## Overview

AquaSense is a proposed centralized, multi-tenant smart water management ERP designed to connect smart water meters with utility business operations through a unified digital platform.

The project aims to help water utilities improve operational efficiency, monitor consumption, reduce non-revenue water (NRW), automate billing, manage infrastructure, and deliver better customer services.

AquaSense is designed for national-scale deployment, supporting independent water utilities, configurable organizational hierarchies, and explicitly authorized aggregate reporting across utilities.

## Project Status

**Current phase: Phase 0 (discovery) completing — Phase 1 (project foundation) in progress.**

The repository contains authoritative specifications plus an initial monorepo foundation (Spring Boot backend, Next.js web shell, Docker Compose for PostgreSQL/Redis, CI). Business modules, Keycloak integration, and IoT hardware adapters are not yet implemented. Physical meter protocol remains unverified — see `docs/integration/IOT_PROTOCOL.md`.

## Project Objectives

- Digitize and centralize water utility operations.
- Integrate smart meters and reliable consumption monitoring.
- Improve water distribution visibility and NRW analysis.
- Automate accurate, auditable billing and payment workflows.
- Support configurable organizational structures and dynamic access control.
- Enable field technicians to manage installations and maintenance.
- Provide actionable analytics and authorized national-level reporting.
- Establish a secure, scalable and maintainable SaaS platform.

## Planned Modules

| Domain | Planned capabilities |
| --- | --- |
| Platform administration | Tenant onboarding, configuration and administration |
| Organization management | Configurable hierarchy, utilities and service areas |
| Identity and authorization | User management, dynamic roles, permissions and scoped access |
| Customer management | Customer profiles, accounts and service connections |
| Device management | Meter registration, provisioning, installation and lifecycle history |
| IoT and metering | Telemetry ingestion, validation, deduplication and device monitoring |
| Consumption management | Usage calculations, trends and abnormal consumption alerts |
| Water distribution | Network monitoring and distribution operations |
| Non-Revenue Water | Water balance, loss analysis and reporting |
| Billing | Tariff versions, billing periods, invoices and adjustments |
| Payments and finance | Payment verification, allocations, reconciliation and financial records |
| Inventory | Stock locations, movements and equipment tracking |
| Maintenance | Technician assignments, work orders and maintenance history |
| GIS | Geographic assets, meter locations and service boundaries |
| Customer service | Support tickets, notifications and customer self-service |
| Analytics and reporting | Dashboards, operational KPIs, exports and authorized aggregate reporting |
| Audit and workflow | Approval workflows, activity history and accountability |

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

The diagram represents the target architecture, not deployed infrastructure. MQTT and broker selection depend on the existing meter protocol; distributed streaming and orchestration will be introduced according to measured requirements.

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

Technology versions and integration choices must be validated before implementation.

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
│   ├── integration/             # IoT protocol (pending hardware)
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

Start by reviewing `srs.md`, `ARCHITECTURE.md`, `SECURITY.md`, `dev-guide.md` and `IMPLEMENTATION_ROADMAP.md`. AI coding agents must also follow `AGENTS.md`.

**Backend:** `cd apps/backend && ./mvnw test` (Java 21)  
**Web:** `cd apps/web && npm run build`  
**Infrastructure:** `docker compose up -d postgres redis`

Full steps: `docs/operations/LOCAL_DEVELOPMENT.md`.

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

Contributors should review the project documentation, discuss significant design changes before implementation, and submit focused changes with appropriate tests and documentation updates. Do not commit credentials, private customer information or production configuration secrets.

## License

A license has not been confirmed for this repository. Public visibility does not itself grant permission to reuse or redistribute the project. Licensing terms should be established by the repository owner.

---

**AquaSense — Connecting smart water infrastructure with intelligent utility management.**

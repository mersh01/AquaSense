# AquaSense — Implementation Roadmap

**Document:** `IMPLEMENTATION_ROADMAP.md`  
**Project:** AquaSense Smart Water Management ERP  
**Deployment:** Multi-Tenant SaaS  
**Target Scale:** National  
**Backend:** Java 21 + Spring Boot  
**Frontend:** Next.js + React + TypeScript  
**Mobile:** Flutter  
**Architecture:** Modular Monolith + Event-Driven Integration  
**Status:** Proposed Implementation Plan

---

# 1. Purpose

This document defines the implementation strategy and development sequence for AquaSense.

AquaSense is a smart water management platform that integrates smart water meters, customer management, utility operations, billing, payments, inventory, GIS, maintenance, analytics, and administrative management.

The implementation must prioritize:

- A secure and maintainable foundation.
- Configurable organizational structures.
- Multi-tenant SaaS architecture.
- Reliable integration with existing smart meter hardware.
- Reusable frontend and backend components.
- Strong data integrity.
- Scalable telemetry processing.
- Incremental delivery of working features.

Development should proceed in phases. Each phase must have clear deliverables, acceptance criteria, and testing requirements.

# 2. Implementation Strategy

## 2.1 Development Approach

Use an incremental, vertical-slice development approach.

A vertical slice means completing a feature across all required layers:

1. Database design.
2. Backend domain and business logic.
3. API implementation.
4. Authorization.
5. Frontend interface.
6. Testing.
7. Documentation.

Do not build the entire backend first and postpone frontend integration until the end.

Each completed feature should be usable and testable.

## 2.2 Development Priorities

The priorities are:

1. Architecture and project foundation.
2. Tenant and organization management.
3. Identity and authorization.
4. Customer and service management.
5. Smart meter and device management.
6. Telemetry ingestion and meter readings.
7. Consumption calculations.
8. Tariffs and billing.
9. Payments.
10. Inventory and maintenance.
11. GIS and analytics.
12. Mobile applications.
13. Production hardening and national rollout.

## 2.3 Delivery Principles

- Build the simplest architecture that meets current requirements.
- Preserve module boundaries.
- Avoid premature microservices.
- Implement security from the beginning.
- Complete migrations and tests with each feature.
- Use real hardware integration tests where possible.
- Keep configuration separate from application code.
- Do not introduce placeholder business logic into production features.
- Document important technical decisions.

# 3. Phase Overview

| Phase | Name | Main outcome |
|---|---|---|
| 0 | Requirements and discovery | Confirm business and hardware requirements |
| 1 | Architecture and project foundation | Working development environment and project structure |
| 2 | Multi-tenancy and organization | Tenant and configurable hierarchy |
| 3 | Identity and authorization | Secure authentication and dynamic permissions |
| 4 | Core utility management | Customers, connections and service areas |
| 5 | Device management | Meter registration and lifecycle |
| 6 | IoT and telemetry | Reliable meter data ingestion |
| 7 | Consumption and monitoring | Consumption calculations and alerts |
| 8 | Billing and tariffs | Invoice generation and billing operations |
| 9 | Payments and finance | Payment processing and reconciliation |
| 10 | Operational management | Inventory and maintenance |
| 11 | GIS and analytics | Geographic and management reporting |
| 12 | Mobile applications | Customer and technician mobile workflows |
| 13 | Production readiness | Secure, reliable SaaS deployment |
| 14 | Pilot and national rollout | Controlled deployment and expansion |

Phases can overlap when dependencies are satisfied, but foundational dependencies must not be skipped.

# 4. Phase 0 — Requirements and Discovery

**Objective:** Establish verified business, technical, hardware, and operational requirements before major implementation.

## Tasks

### Business requirements
- Identify tenant types and ownership.
- Define utility operating structures.
- Identify user categories and responsibilities.
- Define customer account workflows.
- Define meter installation and replacement workflows.
- Document billing and payment processes.
- Identify inventory and maintenance workflows.
- Define management and reporting requirements.

### Hardware requirements
- Document the existing smart meter hardware.
- Record every hardware component and model.
- Document communication capabilities.
- Confirm supported network technologies.
- Define telemetry payload formats.
- Determine device identification.
- Confirm transmission intervals.
- Test connectivity and reliability.
- Document power and battery characteristics.

### Technical requirements
- Estimate initial and future meter counts.
- Estimate telemetry volume.
- Define data retention requirements.
- Establish security requirements.
- Define availability and recovery targets.
- Identify external integrations.
- Establish hosting and data residency requirements.

## Deliverables

- Confirmed business requirements.
- Hardware integration specification.
- Initial domain model.
- Initial data model.
- Architecture Decision Records.
- Initial project backlog.
- Acceptance criteria for MVP.

## Exit criteria

- Critical business workflows are documented.
- Hardware communication is understood.
- Tenant and organizational concepts are agreed upon.
- MVP scope is approved.
- Major architectural risks are identified.

# 5. Phase 1 — Architecture and Project Foundation

**Objective:** Establish a consistent, secure, testable development environment.

## Backend

- Initialize Java 21 and Spring Boot.
- Configure Maven.
- Configure Spring Modulith.
- Configure Spring Security.
- Configure PostgreSQL.
- Integrate Flyway.
- Configure OpenAPI.
- Add centralized exception handling.
- Establish logging and validation.
- Create shared configuration and utilities.
- Add automated unit and integration tests.

## Frontend

- Initialize Next.js, React, and TypeScript.
- Configure Tailwind CSS.
- Establish the design system.
- Integrate shadcn/ui where appropriate.
- Configure reusable layout components.
- Establish API client architecture.
- Configure form validation.
- Implement error and loading states.
- Establish frontend testing.

## Infrastructure

- Create Docker development environments.
- Configure environment variables.
- Establish local development documentation.
- Configure CI pipelines.
- Add code formatting and static analysis.
- Establish development, testing, staging, and production configurations.

## Deliverables

- Working backend application.
- Working frontend application.
- Database connection and migrations.
- Initial CI pipeline.
- Local development environment.
- Shared coding standards.
- Automated test foundation.

## Exit criteria

- Developers can run the project locally.
- Backend and frontend communicate successfully.
- Database migrations execute reliably.
- Automated tests run in CI.
- No production secrets are stored in source control.

# 6. Phase 2 — Multi-Tenancy and Organization Management

**Objective:** Implement the organizational foundation of the SaaS platform.

This phase is critical because most other business modules depend on tenant ownership and organizational scope.

## Features

### Tenant management
- Create and manage tenants.
- Activate and deactivate tenants.
- Configure tenant information.
- Configure tenant-specific settings.
- Define tenant subscription and service limits where required.

### Organization management
- Create organizational units.
- Configure organizational levels.
- Define parent-child relationships.
- Assign organizational units to tenants.
- Move units while preserving historical relationships where required.
- Activate and deactivate organizational units.
- Define service areas.

### Tenant isolation
- Implement tenant context resolution.
- Enforce tenant ownership in backend services.
- Apply tenant-aware database access.
- Isolate tenant files and reports.
- Add cross-tenant access tests.

## Deliverables

- Tenant management APIs.
- Organization management APIs.
- Configurable hierarchy interface.
- Tenant isolation implementation.
- Organization selector components.
- Tenant and hierarchy integration tests.

## Exit criteria

- Multiple tenants can coexist.
- Tenants cannot access one another's data.
- Organizational structures can be configured without code changes.
- Organization-scoped access can be enforced.
- Tenant context works for synchronous and asynchronous operations.

# 7. Phase 3 — Identity and Authorization

**Objective:** Provide secure user authentication and dynamic access control.

## Features

### Authentication
- Deploy and configure Keycloak.
- Integrate OpenID Connect.
- Implement login and logout.
- Configure password policies.
- Support multi-factor authentication.
- Implement token validation.

### User management
- Create and manage users.
- Assign users to tenants.
- Assign organizational units.
- Activate and deactivate accounts.
- Manage user sessions.

### Dynamic authorization
- Create roles.
- Create permissions.
- Assign permissions to roles.
- Assign roles to users.
- Define organizational scope.
- Support ABAC policies.
- Support permission changes and cache invalidation.

### Authorization examples

| Role | Example permission scope |
|---|---|
| Platform Administrator | Platform administration |
| Utility Administrator | Assigned tenant |
| Regional Manager | Assigned regional unit and descendants |
| Billing Officer | Authorized billing scope |
| Technician | Assigned work orders and service area |
| Customer | Own customer account |

These are examples, not fixed application roles. Actual roles and permissions must be configurable.

## Deliverables

- Keycloak integration.
- User management.
- Dynamic role and permission management.
- Backend authorization framework.
- Frontend permission-aware navigation.
- Authorization test suite.

## Exit criteria

- Users can authenticate.
- Administrators can configure roles and permissions.
- Backend endpoints enforce permissions.
- Organizational scope is enforced.
- Unauthorized cross-tenant and cross-organization access is rejected.

# 8. Phase 4 — Core Utility and Customer Management

**Objective:** Build the foundational utility and customer workflows.

## Features

### Customer management
- Customer registration.
- Customer profile management.
- Customer account numbers.
- Customer contact information.
- Customer classification.
- Customer status management.
- Customer search and filtering.
- Customer document management.

### Water service management
- Service connection registration.
- Service location.
- Connection status.
- Connection history.
- Customer-to-connection relationships.
- Meter assignment history.
- Service activation and suspension workflows.

### Service areas
- Assign customers and connections to organizational service areas.
- Support geographic and administrative relationships.
- Provide service-area filtering.

## Deliverables

- Customer management module.
- Service connection module.
- Customer APIs.
- Customer management interface.
- Customer search and filtering.
- Audit records.

## Exit criteria

- Utility staff can register and manage customers.
- Customers can be associated with service connections.
- Service connections can be assigned to organizational scopes.
- Customer data is tenant-isolated.

# 9. Phase 5 — Smart Meter and Device Management

**Objective:** Establish the digital registry and lifecycle management for physical meters.

## Features

- Device registration.
- Unique device identifiers.
- Device model and hardware information.
- Device communication configuration.
- Device-to-customer assignment.
- Device-to-service-connection assignment.
- Installation and replacement records.
- Device activation and deactivation.
- Device status monitoring.
- Device maintenance history.
- Device credentials and provisioning.
- Device capability management.

## Device lifecycle

```text
REGISTERED
    ↓
PROVISIONED
    ↓
INSTALLED
    ↓
ACTIVE
    ↓
MAINTENANCE
    ↓
REPLACED / DECOMMISSIONED
```

The final state transitions must reflect the actual operational process.

## Deliverables

- Device management module.
- Device registration APIs.
- Device registry.
- Installation and replacement workflows.
- Device management dashboard.
- Device lifecycle audit trail.

## Exit criteria

- Every registered meter has a unique identity.
- Devices can be assigned to service connections.
- Installation and replacement history is preserved.
- Device ownership and tenant scope are enforced.
- Device credentials are managed securely.

# 10. Phase 6 — IoT and Telemetry Integration

**Objective:** Establish reliable communication between physical meters and AquaSense.

This phase must be developed against the actual hardware and verified communication protocol.

## Features

### MQTT infrastructure
- Configure EMQX.
- Establish device authentication.
- Define MQTT topic conventions.
- Configure secure communication.
- Configure device connection monitoring.

### Telemetry ingestion
- Implement message ingestion.
- Validate device identity.
- Validate payload structure.
- Validate timestamps and reading values.
- Detect duplicate messages.
- Handle delayed and out-of-order messages.
- Handle invalid readings.
- Record processing failures.

### Event processing
- Publish validated reading events.
- Introduce Kafka if the workload requires distributed event streaming.
- Implement idempotent consumers.
- Implement retry and dead-letter handling.
- Monitor event processing delays.

### Device monitoring
- Last communication time.
- Online/offline status.
- Battery status, if supported.
- Communication failures.
- Abnormal readings.
- Device health indicators.

## Deliverables

- MQTT integration.
- Device authentication.
- Telemetry ingestion service.
- Telemetry data schema.
- Reading storage.
- Device monitoring dashboard.
- Hardware integration test results.

## Exit criteria

- Real hardware can send data to AquaSense.
- Valid readings are stored correctly.
- Duplicate messages do not create duplicate readings.
- Invalid messages are safely rejected or quarantined.
- Offline and delayed devices are handled.
- Telemetry processing is observable.

# 11. Phase 7 — Consumption and Monitoring

**Objective:** Convert validated readings into meaningful consumption information.

## Features

- Reading history.
- Reading validation.
- Consumption calculation.
- Consumption by billing period.
- Daily and monthly summaries.
- Abnormal consumption detection.
- Potential leak alerts.
- Unusual usage alerts.
- Missing reading detection.
- Meter reading comparison.
- Customer consumption history.

## Deliverables

- Consumption calculation service.
- Reading validation workflows.
- Consumption APIs.
- Customer consumption dashboard.
- Utility consumption dashboard.
- Alert rules and notifications.

## Exit criteria

- Consumption calculations are verified against test cases.
- Historical readings can be queried efficiently.
- Invalid or suspicious readings can be reviewed.
- Alerts are generated according to approved rules.

# 12. Phase 8 — Tariffs and Billing

**Objective:** Implement accurate and auditable water billing.

## Features

### Tariff management
- Configurable tariff plans.
- Customer classification.
- Consumption-based tariff rules.
- Effective dates.
- Tariff version history.
- Approved tariff changes.

### Billing
- Billing periods.
- Billing account management.
- Consumption selection.
- Invoice calculation.
- Invoice generation.
- Invoice status management.
- Adjustments and corrections.
- Customer billing history.
- Billing reports.

### Billing controls
- Prevent duplicate invoices.
- Preserve historical tariff versions.
- Record calculation details.
- Support approval workflows where required.
- Maintain audit trails.

## Deliverables

- Tariff management.
- Billing calculation engine.
- Invoice management.
- Billing APIs.
- Billing interface.
- Invoice generation.
- Billing test suite.

## Exit criteria

- Billing calculations match approved tariff rules.
- Historical invoices remain reproducible and auditable.
- Duplicate billing is prevented.
- Adjustments are traceable.
- Billing is tenant- and organization-aware.

# 13. Phase 9 — Payments and Financial Management

**Objective:** Support secure payment processing and financial reconciliation.

## Features

- Payment provider integration.
- Payment initiation.
- Payment verification.
- Payment callbacks.
- Payment status tracking.
- Transaction references.
- Customer account updates.
- Payment reconciliation.
- Refund handling.
- Payment failure management.
- Financial reports.

## Deliverables

- Payment module.
- Payment provider integration.
- Payment transaction records.
- Reconciliation workflow.
- Payment dashboard.
- Audit and security tests.

## Exit criteria

- Payment callbacks are authenticated and validated.
- Duplicate callbacks do not duplicate payments.
- Payment status is traceable.
- Failed and reversed payments are handled correctly.
- Reconciliation results are auditable.

# 14. Phase 10 — Inventory and Maintenance

**Objective:** Support physical utility operations and field maintenance.

## Inventory features

- Inventory locations.
- Meter stock.
- Spare parts.
- Stock receipts.
- Stock transfers.
- Stock issues.
- Stock adjustments.
- Low-stock alerts.
- Inventory reports.

### Material request, custody, and customer registration (approved extension)

**Design:** `docs/design/MATERIAL_REQUEST_HANDOVER_AND_REGISTRATION.md`  
**ADR:** `docs/adr/ADR-0005-material-request-custody-and-registration.md`

Deliver in five increments after baseline stock/maintenance APIs are stable:

1. Custody stock locations (`holder_user_id`), serial transfers, material requests + approval + reservations. **(backend done; web list/submit/workflow in inventory workspace)**
2. Store handover, recipient receipt (including partial/dispute), returns. **(backend done; web handover/receive/return in request drawer)**
3. Work-order use from holdings; meter install/replace from held serials only. **(backend done)**
4. Customer approval surfaces for all customer-purpose work; `customer_materials` registration; optional invoice charges. **(portal work reviews + connection materials UI; register on field process/wo complete; list APIs; portal parts show item names — invoice charges pending)**
5. `material_events` history, reconciliation reports, supervisor conflict resolution. **(per-request events API + web history; holdings API + “My holdings” UI; material request web supports serial lines — global events/reconciliation pending)**

**Exit criteria (additions):**

- Technician cannot consume more than held; duplicate submissions are idempotent.
- Store, custody, installed, and written-off quantities reconcile.
- Rejected customer work does not register `customer_materials` or invoice charges.

## Maintenance features

- Maintenance requests.
- Fault reporting.
- Work orders.
- Technician assignments.
- Maintenance scheduling.
- Installation and replacement activities.
- Maintenance status tracking.
- Maintenance history.
- Supporting photographs and documents.

## Deliverables

- Inventory module.
- Maintenance module.
- Work-order workflows.
- Technician assignment interface.
- Inventory dashboards.
- Audit history.

## Exit criteria

- Stock movements are recorded.
- Inventory balances are traceable.
- Work orders can be assigned and completed.
- Maintenance operations are linked to the relevant devices and service connections.

# 15. Phase 11 — GIS and Analytics

**Objective:** Provide geographic visibility and operational intelligence.

## GIS features

- Map customer locations.
- Map meter locations.
- Manage service boundaries.
- Display utility assets.
- Filter assets by organization.
- Visualize network infrastructure where data is available.
- Support geographic search.

## Analytics features

- Total registered customers.
- Active connections.
- Installed meters.
- Active and offline meters.
- Total water consumption.
- Billing performance.
- Payment collection.
- Outstanding balances.
- Maintenance statistics.
- Inventory status.
- Geographic performance.

## Deliverables

- GIS module.
- PostGIS integration.
- Geographic dashboards.
- Reporting APIs.
- Management dashboards.
- Export functionality.

## Exit criteria

- Authorized users can view geographic data.
- Dashboards respect tenant and organizational scopes.
- Reports reconcile with source business records.
- Large reports do not overload transactional operations.

# 16. Phase 12 — Mobile Applications

**Objective:** Provide mobile access for customers and field personnel.

## Customer mobile application

- Secure login.
- Customer profile.
- Consumption history.
- Invoice history.
- Payment information.
- Notifications.
- Support requests.

## Technician mobile application

- Technician login.
- Assigned work orders.
- Device information.
- Meter installation and replacement.
- Inspection forms.
- Photographs.
- Maintenance updates.
- Offline data capture.
- Synchronization.

## Deliverables

- Flutter application foundation.
- Customer workflows.
- Technician workflows.
- Secure API integration.
- Offline synchronization.
- Mobile testing.

## Exit criteria

- Mobile users can perform authorized operations.
- Offline workflows synchronize safely.
- Duplicate submissions are prevented.
- Mobile permissions match backend authorization.

# 17. Phase 13 — Production Readiness

**Objective:** Prepare AquaSense for secure, reliable production operation.

## Infrastructure

- Production hosting.
- Container registry.
- Kubernetes configuration where justified.
- Load balancing.
- Database deployment.
- Backup configuration.
- Object storage.
- Network security.
- Secrets management.
- TLS certificates.

## Reliability

- Health checks.
- Monitoring.
- Alerting.
- Centralized logging.
- Distributed tracing.
- Backup restoration tests.
- Disaster recovery procedures.
- Failure and recovery testing.

## Security

- Security assessment.
- Vulnerability scanning.
- Dependency scanning.
- Penetration testing.
- Tenant isolation testing.
- Authorization testing.
- IoT security testing.
- Audit-log verification.

## Performance

- API load testing.
- Database performance testing.
- Telemetry throughput testing.
- Concurrent user testing.
- Reporting performance testing.
- Capacity planning.

## Deliverables

- Production deployment configuration.
- Operational runbooks.
- Security assessment.
- Performance test reports.
- Backup and recovery procedures.
- Monitoring dashboards.
- Production release checklist.

## Exit criteria

- Critical security issues are resolved.
- Performance meets agreed targets.
- Backup restoration is verified.
- Monitoring and alerting are operational.
- Production deployment is repeatable.
- Operational responsibilities are assigned.

# 18. Phase 14 — Pilot and National Rollout

**Objective:** Validate AquaSense in real utility operations before expanding deployment.

## Pilot activities

- Select pilot utility or service area.
- Configure tenant and organizational structure.
- Register customers and meters.
- Install and provision devices.
- Verify telemetry.
- Validate consumption calculations.
- Run billing in a controlled environment.
- Test payment integrations.
- Train administrators and utility staff.
- Collect operational feedback.

## Pilot evaluation

Evaluate:

- Device connectivity.
- Reading accuracy.
- Telemetry reliability.
- Battery and communication performance.
- Customer registration quality.
- Billing accuracy.
- Payment reconciliation.
- User adoption.
- System availability.
- Support requirements.

## National rollout

After successful pilot approval:

- Expand tenant onboarding.
- Configure additional utility structures.
- Increase device provisioning.
- Expand infrastructure capacity.
- Establish regional operational support.
- Monitor performance and reliability.
- Introduce improvements based on actual usage.

## Exit criteria

- Pilot acceptance criteria are met.
- Critical issues are resolved.
- Utility staff are trained.
- Operational support is established.
- Rollout and recovery procedures are documented.

# 19. MVP Scope

The first MVP should demonstrate a complete, real-world water management workflow rather than attempting to implement every ERP module.

## Recommended MVP features

| Module | MVP scope |
|---|---|
| Tenant | Create and manage tenants |
| Organization | Configurable organizational units |
| Identity | Authentication and basic dynamic permissions |
| Customer | Customer registration and service connections |
| Device | Meter registration and assignment |
| IoT | Real meter telemetry ingestion |
| Metering | Reading history and validation |
| Consumption | Consumption calculation |
| Billing | Basic configurable tariff and invoice generation |
| Dashboard | Customer, meter, consumption and billing summaries |
| Audit | Record important administrative and financial actions |

Payments, inventory, advanced GIS, and mobile workflows can follow after the core end-to-end process is verified, unless pilot requirements make any of them essential.

## MVP acceptance workflow

The MVP must successfully demonstrate:

```text
Create Tenant
     ↓
Configure Organization
     ↓
Create User and Assign Permissions
     ↓
Register Customer
     ↓
Create Service Connection
     ↓
Register and Assign Meter
     ↓
Receive Real Meter Reading
     ↓
Validate Reading
     ↓
Calculate Consumption
     ↓
Generate Invoice
     ↓
View Customer Billing Information
```

This workflow is the minimum integrated proof that AquaSense works as a smart water management platform.

# 20. Testing Strategy

Testing must happen continuously rather than at the end.

| Testing type | Purpose |
|---|---|
| Unit testing | Verify business logic |
| Integration testing | Verify module and database interactions |
| API testing | Verify endpoints and validation |
| Authorization testing | Verify role, permission and scope restrictions |
| Tenant isolation testing | Prevent cross-tenant access |
| Hardware testing | Verify actual device communication |
| Telemetry testing | Verify message processing and data integrity |
| Billing testing | Verify tariff and invoice calculations |
| Payment testing | Verify transaction and reconciliation behavior |
| Performance testing | Validate expected workloads |
| Security testing | Identify vulnerabilities |
| End-to-end testing | Validate complete business workflows |

Every completed module must include automated tests for its critical business rules and authorization boundaries.

# 21. Development Team and Parallel Work

Development can be parallelized after the shared foundations are stable.

Suggested workstreams:

| Workstream | Responsibilities |
|---|---|
| Architecture and Platform | Project structure, CI/CD, shared infrastructure |
| Backend Core | Tenants, organization, identity and authorization |
| Frontend | Design system, shared components and business interfaces |
| IoT | MQTT, device provisioning and telemetry |
| Utility Operations | Customers, service connections, devices and maintenance |
| Finance | Consumption, tariffs, billing and payments |
| Mobile | Customer and technician applications |
| QA and Security | Automated tests, security and performance validation |

Parallel work must follow agreed API contracts, domain models, naming conventions, and module ownership.

Do not allow multiple developers or agents to independently redefine shared database models or authorization behavior.

# 22. AI-Assisted Development Workflow

AI coding agents may be used to accelerate implementation, but all work must follow project documentation.

Before starting a task, an agent must:

1. Read `AGENTS.md`.
2. Read `ARCHITECTURE.md`.
3. Read relevant sections of `dev-guide.md`.
4. Read the affected module documentation.
5. Inspect existing code before proposing changes.
6. Confirm dependencies and acceptance criteria.

For each task:

1. Define a small, specific implementation scope.
2. Identify affected modules and files.
3. Confirm API and database contracts.
4. Implement the feature.
5. Add tests.
6. Run formatting and validation.
7. Review security and tenant isolation.
8. Update documentation.
9. Report changed files, tests, limitations, and remaining work.

AI-generated code must not be merged without review and verification.

# 23. Definition of Done

A feature is complete only when:

- Business requirements are satisfied.
- Database migrations are included where needed.
- Backend logic follows module boundaries.
- APIs are documented.
- Authorization is enforced.
- Tenant isolation is verified.
- Frontend behavior is implemented.
- Validation and error handling are included.
- Automated tests pass.
- No secrets are exposed.
- Relevant documentation is updated.
- Code review is completed.
- Acceptance criteria are met.

# 24. Project Documentation Structure

Maintain the following project documentation:

```text
aquasense/
├── AGENTS.md
├── ARCHITECTURE.md
├── dev-guide.md
├── IMPLEMENTATION_ROADMAP.md
├── SECURITY.md
├── DATABASE_DESIGN.md
├── API_STANDARDS.md
├── DOMAIN_MODEL.md
├── DEPLOYMENT.md
├── TESTING_STRATEGY.md
├── CHANGELOG.md
│
└── docs/
    ├── adr/
    ├── hardware/
    ├── business-requirements/
    ├── modules/
    ├── api/
    └── operations/
```

Each document has a specific purpose. Avoid duplicating detailed implementation rules across documents.

# 25. Roadmap Governance

This roadmap is a phased implementation plan, not a fixed calendar.

The project lead should maintain:

- Phase status.
- Feature status.
- Dependencies.
- Blockers.
- Risks.
- Acceptance results.
- Release versions.
- Architecture decisions.

Suggested status values:

- NOT_STARTED
- IN_PROGRESS
- BLOCKED
- IN_REVIEW
- COMPLETED

A phase must not be marked complete until its exit criteria are verified.

Major changes to scope, technology, architecture, or business requirements should be reviewed and documented.

---

# 26. Final Implementation Direction

Build AquaSense in the following order:

**Foundation → SaaS Core → Identity → Utility Management → Devices → IoT → Consumption → Billing → Payments → Operations → Analytics → Mobile → Production → National Rollout.**

The most important early milestone is a working end-to-end MVP using the actual smart meter hardware.

Do not spend the early development stages building every possible ERP feature. First prove that the platform can securely manage a tenant, register a customer and meter, receive real readings, calculate consumption, and generate a correct invoice.

Once that workflow is reliable, expand the platform module by module.
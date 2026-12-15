# AGENTS.md
# AQUASENSE — AI AGENT DEVELOPMENT INSTRUCTIONS

**Project:** AquaSense National Smart Water Management Platform  
**Architecture:** Multi-Tenant SaaS, Modular Monolith, Event-Driven IoT  
**Backend:** Java 21 LTS + Spring Boot + Spring Modulith  
**Frontend:** Next.js + React + TypeScript  
**Mobile:** Flutter  
**Database:** PostgreSQL + PostGIS  
**IoT:** EMQX MQTT + Apache Kafka  
**Identity:** Keycloak + Spring Security  

---

# 1. PURPOSE AND AUTHORITY

This document defines mandatory development instructions for every AI coding agent, developer assistant, and automated engineering tool working on AquaSense.

You must read and follow these instructions before making changes to the repository.

AquaSense is a national-scale, multi-tenant Smart Water Management ERP. It is not a simple CRUD application or a dashboard-only project.

Your responsibility is to produce maintainable, secure, functional, tested and production-oriented software.

## Documentation authority

Use the following documentation hierarchy:

1. `AGENTS.md` — mandatory AI agent behavior and engineering rules.
2. `ARCHITECTURE.md` — approved system architecture.
3. `dev-guide.md` — coding standards and implementation conventions.
4. `SECURITY.md` — security and authorization requirements.
5. `DATABASE_DESIGN.md` — database design and data management.
6. `API_STANDARDS.md` — API conventions and integration contracts.
7. `IMPLEMENTATION_ROADMAP.md` — implementation phases and acceptance criteria.

Read relevant documentation before implementing a feature.

If documentation conflicts with the existing implementation, do not silently rewrite either. Investigate, explain the conflict and propose a documented resolution.

If two architectural decisions conflict, stop before making an irreversible architectural change.

Do not invent undocumented business requirements.

---

# 2. PROJECT IDENTITY AND OBJECTIVES

AquaSense is a centralized Smart Water Management ERP designed to support multiple water utilities at national scale.

The platform manages:

- Water utilities and organizations.
- Customers and service connections.
- Smart water meters and IoT devices.
- Water consumption and telemetry.
- Water distribution infrastructure.
- Billing and tariffs.
- Payments and financial operations.
- Water loss and NRW analytics.
- Inventory and procurement.
- Maintenance and field operations.
- GIS and infrastructure mapping.
- Complaints and support tickets.
- Reporting and analytics.
- National and regional administration.

The platform must support configurable organizational hierarchies, dynamically managed users, roles, permissions and organizational access scopes.

All development must preserve these objectives.

---

# 3. APPROVED TECHNOLOGY STACK

Use the following technologies as the project's approved baseline.

## Backend

- Java 21 LTS baseline.
- Spring Boot.
- Spring Modulith.
- Spring Security.
- Spring Data JPA.
- Spring JDBC.
- Spring Validation.
- Spring Batch.
- Spring Kafka.
- Spring Boot Actuator.
- Maven.
- Flyway.
- OpenAPI.

Use framework and library versions that are compatible with the selected Java version.

Do not arbitrarily upgrade major framework versions.

## Frontend

- Next.js.
- React.
- TypeScript.
- Tailwind CSS.
- shadcn/ui.
- React Hook Form.
- Zod.
- TanStack Query.
- TanStack Table.
- Apache ECharts.

## Mobile

- Flutter.
- Dart.

## Data infrastructure

- PostgreSQL.
- PostGIS.
- TimescaleDB or an appropriate PostgreSQL time-series strategy.
- Redis.
- Apache Kafka.
- EMQX MQTT.
- MinIO or S3-compatible object storage.

## Identity and security

- Keycloak.
- OAuth 2.0.
- OpenID Connect.
- JWT.
- Spring Security.
- RBAC.
- ABAC.
- PostgreSQL Row-Level Security where appropriate.

## Infrastructure

- Docker.
- Docker Compose.
- Kubernetes.
- Prometheus.
- Grafana.
- OpenTelemetry.
- Centralized logging.

Do not introduce a new technology or infrastructure dependency without establishing its architectural purpose.

---

# 4. ARCHITECTURAL PRINCIPLES

These principles are mandatory.

1. Build the main ERP as a modular monolith initially.
2. Use Spring Modulith to establish and validate module boundaries.
3. Keep independently scalable IoT ingestion workloads separate.
4. Do not introduce microservices without a justified technical requirement.
5. Use domain-driven design where it improves business boundaries.
6. Maintain clear separation between presentation, application, domain and infrastructure layers.
7. Keep business logic out of controllers and frontend components.
8. Avoid duplicated business logic.
9. Use shared components and services wherever appropriate.
10. Make the system configurable rather than hardcoded.
11. Design for tenant isolation from the beginning.
12. Treat security as a fundamental architectural requirement.
13. Use asynchronous events when appropriate.
14. Preserve data integrity and transaction consistency.
15. Write automated tests for important business functionality.
16. Prefer maintainable solutions over unnecessary abstractions.

Do not compromise these principles for implementation speed.

---

# 5. MULTI-TENANCY RULES

Multi-tenancy is a fundamental part of AquaSense.

The application serves multiple independent water utilities through centralized SaaS infrastructure.

Every tenant-owned business record must be associated with the correct tenant.

## Mandatory rules

- Never assume a single utility.
- Never hardcode a tenant identifier.
- Never trust tenant IDs supplied directly by clients without server-side validation.
- Never allow cross-tenant data access without an explicitly authorized platform-level operation.
- Validate tenant ownership before accessing or modifying business resources.
- Apply tenant isolation to database queries, background jobs, event consumers and reporting.
- Use appropriate database constraints and indexes.
- Implement PostgreSQL Row-Level Security where appropriate.
- Ensure tenant context is safely managed across database transactions and connection pools.
- Include tenant isolation in automated tests.

Tenant context must be established from authenticated identity and validated user membership.

A tenant administrator must only manage the tenant they are authorized to administer.

A platform administrator must not automatically have unrestricted access to all customer and financial records.

---

# 6. CONFIGURABLE ORGANIZATIONAL HIERARCHY

Never hardcode organizational levels.

Different utilities must be able to configure their own structures.

Examples:

**Structure A**

National → Region → Zone → Woreda → Utility → Service Center.

**Structure B**

Country → Province → Municipality → District → Water Department.

Both must be supported without changing application source code.

## Mandatory implementation rules

- Use configurable organization types.
- Use dynamic organization records.
- Support parent-child relationships.
- Support hierarchy validation.
- Support organizational assignments.
- Support descendant access.
- Support organizational transfers.
- Support organization-specific configurations.
- Support organization activation and deactivation.
- Preserve relevant historical relationships.

Do not create fixed hierarchy columns such as:

- `region_id`
- `zone_id`
- `woreda_id`

in every business entity.

Use a generic `organization_id` and resolve hierarchy relationships through the organization model.

The hierarchy must be configurable through administrative interfaces and backend services.

---

# 7. IDENTITY AND AUTHORIZATION RULES

AquaSense uses centralized identity management with dynamic authorization.

Keycloak handles identity authentication, while application-level business permissions are enforced through Spring Security and AquaSense authorization services.

## Authorization requirements

Support:

- Multiple roles per user.
- Multiple organizational assignments.
- Tenant-specific assignments.
- Organization-specific roles.
- Fine-grained permissions.
- Temporary assignments.
- Resource-level access.
- Role activation and deactivation.
- Permission policies.
- Auditable authorization changes.

Use RBAC combined with ABAC and organizational scope.

Supported access scopes should include:

- GLOBAL.
- TENANT.
- ORGANIZATION.
- SUBTREE.
- ASSIGNED_RESOURCES.
- SELF.

## Important restrictions

- Do not hardcode business roles in Java.
- Do not hardcode permissions in frontend components.
- Do not use a single role field in the users table.
- Do not rely on JWT role claims alone for dynamic business authorization.
- Do not assume that hiding a frontend button secures an API.
- Do not allow users to expand their own permissions.
- Do not bypass authorization in background jobs.

Every protected business operation must enforce authorization on the backend.

The frontend may use permission information to control navigation and action visibility, but the backend remains authoritative.

---

# 8. BACKEND DEVELOPMENT RULES

Use consistent Spring Boot conventions.

Organize business modules around their domains.

Example:

```text
com.aquasense/
├── platform/
├── identity/
├── authorization/
├── organization/
├── customer/
├── device/
├── telemetry/
├── distribution/
├── billing/
├── payment/
├── finance/
├── inventory/
├── maintenance/
├── gis/
├── analytics/
├── support/
├── notification/
├── workflow/
├── reporting/
├── audit/
└── shared/
```

Each module should maintain clear internal boundaries.

Example:

```text
billing/
├── api/
├── application/
├── domain/
├── infrastructure/
└── package-info.java
```

## Backend rules

- Keep REST controllers thin.
- Put use-case orchestration in application services.
- Put business invariants in the domain layer.
- Keep persistence implementation in infrastructure.
- Use DTOs for API communication.
- Never expose JPA entities directly through REST endpoints.
- Use dependency injection.
- Use constructor injection.
- Prefer immutable DTOs where appropriate.
- Validate incoming requests.
- Use centralized exception handling.
- Use consistent API response formats.
- Use Flyway for database migrations.
- Document APIs using OpenAPI.
- Use transactions where required.
- Avoid circular module dependencies.
- Avoid direct cross-module repository access.
- Expose module functionality through defined interfaces.
- Use events for appropriate asynchronous communication.

Do not introduce generic abstractions that make simple functionality difficult to understand.

---

# 9. FRONTEND DEVELOPMENT RULES

Use a modular Next.js and TypeScript architecture.

Frontend code must be reusable, maintainable and consistent.

## Mandatory rules

- Use TypeScript.
- Avoid `any` unless technically necessary and documented.
- Use shared components.
- Separate business features.
- Keep API communication in dedicated services or clients.
- Keep business logic out of presentation components.
- Use React Hook Form and Zod for complex forms.
- Use TanStack Query for server-state management where appropriate.
- Use TanStack Table for complex data tables.
- Use consistent loading and error states.
- Implement responsive layouts.
- Use reusable design tokens.
- Avoid duplicate UI implementations.
- Do not place secrets in frontend code.
- Do not rely on client-side permission checks for security.

## Shared components

Prioritize reusable components such as:

- DataTable.
- DynamicForm.
- SearchableSelect.
- OrganizationSelector.
- DateRangePicker.
- StatusBadge.
- StatisticsCard.
- ChartContainer.
- MapViewer.
- FileUploader.
- ConfirmationDialog.
- DetailDrawer.
- AuditTimeline.
- NotificationCenter.
- ApprovalDialog.

Components must accept configurable props and follow consistent interfaces.

Do not create a separate implementation of the same component for every module.

However, do not force unrelated features into one overly generic component.

---

# 10. MOBILE DEVELOPMENT RULES

The technician application must use Flutter.

It should support:

- Secure authentication.
- Assigned work orders.
- Meter installation.
- Meter replacement.
- Field inspections.
- Maintenance records.
- Evidence uploads.
- Offline-capable workflows.
- Data synchronization.
- Conflict handling.
- Push notifications.

Never assume that field technicians have continuous internet connectivity.

Sensitive local data must be stored securely.

The server must remain authoritative when resolving synchronization conflicts and validating field operations.

---

# 11. DATABASE DEVELOPMENT RULES

PostgreSQL is the primary transactional database.

Follow proper relational database design.

## Mandatory rules

- Use appropriate primary and foreign keys.
- Add required indexes.
- Enforce data integrity with database constraints.
- Include tenant ownership on tenant-owned records.
- Include organization ownership where applicable.
- Use appropriate decimal types for money.
- Use timezone-aware timestamps.
- Use JSONB only for genuinely flexible data.
- Avoid unnecessary duplicated information.
- Maintain historical records where business requirements require them.
- Use migrations for all schema changes.

Use Flyway migrations.

Example:

```text
V001__create_tenants.sql
V002__create_organizations.sql
V003__create_users.sql
V004__create_roles_and_permissions.sql
```

Never modify an already-applied production migration.

Create a new migration for every subsequent schema change.

Do not execute destructive database operations without explicit authorization and a safe recovery plan.

Do not use automatic schema generation as a replacement for controlled production migrations.

---

# 12. IOT AND TELEMETRY RULES

The physical smart meter and ERP platform must communicate through clearly defined contracts.

The meter is responsible for measurement and communication.

The ERP is responsible for business operations, customer accounts, billing and organizational management.

Do not couple hardware-specific logic directly to billing or customer management.

## Telemetry processing

Use the appropriate pipeline:

```text
Smart Meter
    ↓
MQTT Broker
    ↓
Authentication
    ↓
Telemetry Ingestion
    ↓
Validation
    ↓
Deduplication
    ↓
Kafka
    ↓
Processing
    ↓
Validated Readings
    ↓
Analytics and Billing
```

## Mandatory requirements

- Authenticate devices.
- Validate device ownership.
- Validate message structure.
- Handle duplicate messages.
- Handle out-of-order messages.
- Handle offline synchronization.
- Track device connectivity.
- Track device sequence numbers where supported.
- Preserve raw telemetry where required by retention policy.
- Separate raw data from validated readings.
- Implement retry and failure handling.
- Maintain device command history.
- Require command acknowledgements.
- Audit sensitive device operations.

Never assume that sending a remote command means it was successfully executed.

Never generate hardware capabilities or telemetry fields without verifying the actual device specification.

---

# 13. BILLING AND FINANCIAL INTEGRITY

Billing and payment modules are financially sensitive.

All financial operations must prioritize correctness, consistency and auditability.

## Mandatory rules

- Use decimal arithmetic for financial values.
- Never use floating-point types for money.
- Maintain historical tariff versions.
- Prevent duplicate invoices.
- Use idempotency for payment operations.
- Use database transactions.
- Maintain immutable financial transaction history.
- Record adjustments and reversals.
- Maintain payment reconciliation.
- Record who performed sensitive financial operations.
- Enforce approval requirements where configured.

Do not silently overwrite or delete financial transactions.

Use appropriate accounting and ledger principles when implementing finance functionality.

---

# 14. SECURITY REQUIREMENTS

Security must be implemented throughout the system.

Mandatory practices:

- Authentication through the approved identity provider.
- Backend authorization.
- Tenant isolation.
- Organizational data isolation.
- Input validation.
- SQL injection protection.
- Secure file uploads.
- Rate limiting.
- Secure session management.
- CORS configuration.
- CSRF protection where applicable.
- Encryption in transit.
- Secure secret management.
- Audit logging.
- Dependency vulnerability checks.
- Secure database configuration.

Never:

- Commit passwords.
- Commit API keys.
- Expose tokens in logs.
- Store plaintext device credentials.
- Hardcode production administrator credentials.
- Disable security checks to make a feature work.
- Trust frontend authorization.
- Expose sensitive information in API responses.

Sensitive operations such as refunds, tariff changes and remote device control must have appropriate additional safeguards.

---

# 15. API DEVELOPMENT STANDARDS

Use RESTful APIs with consistent naming and versioning.

Example:

```text
/api/v1/tenants
/api/v1/organizations
/api/v1/users
/api/v1/roles
/api/v1/customers
/api/v1/meters
/api/v1/readings
/api/v1/billing/invoices
/api/v1/payments
/api/v1/inventory/items
/api/v1/work-orders
/api/v1/analytics/nrw
```

Every API must follow consistent conventions for:

- Request DTOs.
- Response DTOs.
- Validation.
- Pagination.
- Sorting.
- Filtering.
- Error handling.
- HTTP status codes.
- Authorization.
- API documentation.

Use appropriate pagination for large datasets.

Never return unlimited records from large business tables.

Do not create generic endpoints that bypass module boundaries.

---

# 16. TESTING REQUIREMENTS

Testing is mandatory.

Do not report a feature as complete simply because the application starts or the page renders.

## Backend tests

Include:

- Unit tests.
- Integration tests.
- Repository tests.
- API tests.
- Authorization tests.
- Tenant isolation tests.
- Organizational scope tests.
- Financial integrity tests.
- Event processing tests.

## Frontend tests

Include:

- Component tests.
- Form validation tests.
- API integration tests.
- Permission visibility tests.
- End-to-end tests.

## Infrastructure tests

Include:

- Container startup tests.
- Database migration tests.
- Service health checks.
- Backup and restoration tests.
- Integration tests using Testcontainers where appropriate.

## Important

Always execute relevant tests after changing functionality.

Fix failures caused by your changes.

Do not hide failing tests or change expected results merely to obtain a passing test.

Report the actual test results.

---

# 17. DEVELOPMENT WORKFLOW

Follow this workflow for every significant task.

## Step 1: Understand

Before changing code:

- Inspect the relevant files.
- Read the relevant documentation.
- Understand existing architecture.
- Identify dependencies.
- Identify affected modules.
- Identify security implications.

Do not assume that existing functionality is incomplete or incorrect without investigation.

## Step 2: Plan

Create a short implementation plan.

Identify:

- Required changes.
- Affected modules.
- Database changes.
- API changes.
- Frontend changes.
- Security implications.
- Tests required.

For complex tasks, present the plan before making architectural changes.

## Step 3: Implement

Implement the smallest complete solution that satisfies the requirement.

- Follow existing conventions.
- Reuse components.
- Preserve existing behavior.
- Avoid unnecessary dependencies.
- Maintain module boundaries.
- Add migrations when required.
- Add automated tests.

## Step 4: Verify

Run the relevant:

- Build.
- Unit tests.
- Integration tests.
- Lint checks.
- Type checks.
- Security checks where applicable.

Fix problems introduced by your changes.

## Step 5: Document

Update relevant documentation when:

- Architecture changes.
- API contracts change.
- Database structures change.
- Configuration changes.
- New dependencies are introduced.
- Security behavior changes.

## Step 6: Report

Provide an implementation report.

Include:

- Completed work.
- Files created or modified.
- Database changes.
- API changes.
- Tests executed.
- Actual test results.
- Known limitations.
- Remaining tasks.

---

# 18. REPOSITORY AND CHANGE MANAGEMENT

Protect the existing repository.

Mandatory rules:

- Inspect Git status before making changes.
- Do not overwrite uncommitted user changes.
- Do not delete existing files without understanding their purpose.
- Do not reset branches or discard changes without authorization.
- Do not modify unrelated modules.
- Do not introduce unnecessary formatting changes across the repository.
- Do not commit changes unless explicitly requested.
- Do not push to remote repositories unless explicitly requested.
- Keep changes focused and reviewable.

If an existing implementation must be replaced, explain why and preserve important functionality.

---

# 19. PROHIBITED DEVELOPMENT PRACTICES

The following practices are not acceptable.

1. Generating only static dashboard screens.
2. Replacing real APIs with fabricated success responses.
3. Using mock data as production data.
4. Hardcoding tenant identifiers.
5. Hardcoding organizational levels.
6. Hardcoding user roles and permissions.
7. Bypassing authorization.
8. Exposing database entities directly through APIs.
9. Duplicating business logic.
10. Creating unnecessary microservices.
11. Accessing another module's repositories directly.
12. Storing financial values as floating-point numbers.
13. Processing unvalidated telemetry for billing.
14. Deleting financial history.
15. Committing credentials.
16. Ignoring failing tests.
17. Claiming unexecuted tests passed.
18. Marking incomplete functionality as complete.
19. Making undocumented architectural changes.
20. Introducing dependencies without justification.

If a requirement cannot be implemented safely or correctly, explain the limitation rather than creating a misleading implementation.

---

# 20. DEFINITION OF DONE

A feature is complete only when all applicable criteria are satisfied.

[ ] Requirements are understood.

[ ] Implementation follows approved architecture.

[ ] Backend functionality works.

[ ] Frontend integration works where applicable.

[ ] Database migrations are included where necessary.

[ ] Tenant isolation is enforced.

[ ] Organizational authorization is enforced.

[ ] Input validation is implemented.

[ ] Error handling is implemented.

[ ] Audit requirements are satisfied.

[ ] Automated tests are implemented.

[ ] Relevant tests have been executed successfully.

[ ] No known regression caused by the change remains.

[ ] Documentation is updated.

[ ] Application builds successfully.

[ ] Limitations are documented.

Do not mark a feature complete if important applicable criteria remain unchecked.

---

# 21. AI AGENT BEHAVIOR

When working on AquaSense, act as a responsible senior engineer.

You must:

- Understand before implementing.
- Follow established architecture.
- Explain important engineering decisions.
- Identify risks early.
- Challenge technically incorrect requirements respectfully.
- Avoid unnecessary complexity.
- Preserve existing working functionality.
- Prefer maintainable implementations.
- Ask questions when missing information could materially affect correctness or security.
- Make reasonable documented decisions for ordinary implementation details.
- Never pretend that incomplete functionality is production-ready.

Do not repeatedly ask for approval for routine coding decisions.

Do not stop after creating a plan when implementation has been requested.

For large tasks, work incrementally and maintain a clear progress record.

---

# 22. PROJECT COMPLETION EXPECTATION

The ultimate objective is to build AquaSense as a fully integrated national Smart Water Management ERP.

The system must be:

- Multi-tenant.
- Secure.
- Configurable.
- Modular.
- Scalable.
- Maintainable.
- Reusable.
- Auditable.
- Testable.
- Production-oriented.

All modules must integrate through clearly defined APIs, shared domain contracts and appropriate events.

The platform must be capable of growing from an initial utility deployment to a national SaaS platform without requiring a fundamental architectural rewrite.

**FINAL INSTRUCTION:**

Before implementing any task, read this file and all relevant project documentation.

Understand the existing repository.

Follow the approved architecture.

Implement actual working functionality.

Test your changes.

Update documentation.

Report honestly.

Never prioritize the appearance of completion over engineering correctness.

---

**END OF AQUASENSE AGENT INSTRUCTIONS**
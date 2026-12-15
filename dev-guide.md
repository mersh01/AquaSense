# AQUASENSE — DEVELOPMENT GUIDE

**Document:** Development Guide  
**Project:** AquaSense National Smart Water Management ERP  
**Version:** 1.0  
**Status:** Initial Engineering Standard  
**Architecture:** Multi-Tenant SaaS, Modular Monolith, Event-Driven IoT

---

# 1. INTRODUCTION

## 1.1 Purpose

This document defines the technical development standards for AquaSense.

It establishes consistent implementation practices across backend, frontend, mobile, database, IoT, testing and infrastructure development.

All developers and AI coding agents must follow these conventions.

The objectives are to ensure:

- Consistent code quality.
- Reusable components and services.
- Clear module boundaries.
- Secure application development.
- Maintainable code.
- Reliable database operations.
- Consistent APIs.
- Testable business functionality.
- Scalable infrastructure.
- Predictable development practices.

## 1.2 Project Architecture

AquaSense follows these architectural principles:

- Centralized multi-tenant SaaS.
- Configurable organizational hierarchy.
- Modular monolith for the main ERP.
- Independently deployable IoT services where justified.
- Domain-oriented business modules.
- Event-driven integration.
- Shared frontend design system.
- Centralized identity and authorization.
- Secure database access.

Do not introduce architectural patterns that conflict with the approved architecture.

---

# 2. TECHNOLOGY STANDARDS

## 2.1 Backend

| Technology | Purpose |
|---|---|
| Java 21 LTS | Primary programming language baseline |
| Spring Boot | Backend application framework |
| Spring Modulith | Module organization and validation |
| Spring Security | Application security |
| Spring Data JPA | ORM and persistence |
| Spring JDBC | Specialized SQL operations |
| Spring Validation | Input validation |
| Spring Batch | Batch processing |
| Spring Kafka | Event integration |
| Flyway | Database migrations |
| Maven | Build and dependency management |
| OpenAPI | API documentation |
| JUnit 5 | Testing |
| Mockito | Mocking |

Use compatible stable versions and verify framework compatibility before introducing dependencies.

## 2.2 Frontend

| Technology | Purpose |
|---|---|
| Next.js | Web application framework |
| React | UI development |
| TypeScript | Type safety |
| Tailwind CSS | Styling |
| shadcn/ui | Shared UI primitives |
| React Hook Form | Form management |
| Zod | Validation |
| TanStack Query | Server state |
| TanStack Table | Data tables |
| Apache ECharts | Data visualization |

## 2.3 Mobile

| Technology | Purpose |
|---|---|
| Flutter | Mobile framework |
| Dart | Programming language |
| Dio | HTTP communication |
| Riverpod | State management |
| GoRouter | Navigation |
| Flutter Secure Storage | Secure local storage |

## 2.4 Data and Infrastructure

| Technology | Purpose |
|---|---|
| PostgreSQL | Primary database |
| PostGIS | Geospatial data |
| TimescaleDB or partitioned PostgreSQL | Time-series data |
| Redis | Caching |
| Apache Kafka | Event streaming |
| EMQX | MQTT broker |
| MinIO / S3 | Object storage |
| Keycloak | Identity provider |
| Docker | Containerization |
| Kubernetes | Production orchestration |
| Prometheus | Metrics |
| Grafana | Monitoring |
| OpenTelemetry | Observability |

Do not introduce unnecessary infrastructure components into the initial implementation.

---

# 3. BACKEND DEVELOPMENT STANDARDS

## 3.1 Project Structure

The main backend must follow a modular monolith structure.

Recommended structure:

```text
aquasense-core/
├── src/
│   ├── main/
│   │   ├── java/com/aquasense/
│   │   │   ├── platform/
│   │   │   ├── identity/
│   │   │   ├── authorization/
│   │   │   ├── organization/
│   │   │   ├── customer/
│   │   │   ├── device/
│   │   │   ├── telemetry/
│   │   │   ├── distribution/
│   │   │   ├── billing/
│   │   │   ├── payment/
│   │   │   ├── finance/
│   │   │   ├── inventory/
│   │   │   ├── maintenance/
│   │   │   ├── gis/
│   │   │   ├── analytics/
│   │   │   ├── support/
│   │   │   ├── notification/
│   │   │   ├── workflow/
│   │   │   ├── reporting/
│   │   │   ├── audit/
│   │   │   └── shared/
│   │   │
│   │   └── resources/
│   │       ├── application.yml
│   │       ├── application-dev.yml
│   │       ├── application-test.yml
│   │       └── db/migration/
│   │
│   └── test/
│       └── java/com/aquasense/
│
├── pom.xml
└── Dockerfile
```

## 3.2 Module Internal Structure

Each business module should follow:

```text
customer/
├── api/
│   ├── CustomerController.java
│   ├── CustomerRequest.java
│   └── CustomerResponse.java
│
├── application/
│   ├── CustomerService.java
│   ├── RegisterCustomerUseCase.java
│   └── CustomerQueryService.java
│
├── domain/
│   ├── Customer.java
│   ├── CustomerStatus.java
│   └── CustomerRepository.java
│
├── infrastructure/
│   ├── persistence/
│   ├── mapper/
│   └── adapter/
│
└── package-info.java
```

This structure may be simplified for small modules, but architectural boundaries must remain clear.

## 3.3 Layer Responsibilities

**API layer**

- REST controllers.
- Request and response DTOs.
- HTTP-related validation.
- API documentation.

**Application layer**

- Use cases.
- Business operation orchestration.
- Transaction boundaries.
- Module integration.

**Domain layer**

- Business entities.
- Value objects.
- Domain services.
- Business invariants.
- Domain events.

**Infrastructure layer**

- Database implementations.
- External integrations.
- Message brokers.
- Storage adapters.
- Technical implementations.

Do not put business rules in REST controllers.

Do not let frontend DTOs or database entities become domain models automatically.

## 3.4 Naming Conventions

| Element | Convention | Example |
|---|---|---|
| Classes | PascalCase | CustomerService |
| Methods | camelCase | registerCustomer |
| Variables | camelCase | customerId |
| Constants | UPPER_SNAKE_CASE | MAX_RETRY_COUNT |
| Packages | lowercase | com.aquasense.customer |
| Interfaces | PascalCase | CustomerRepository |
| Enums | PascalCase | CustomerStatus |
| DTOs | Descriptive suffix | CustomerResponse |

Use descriptive names that communicate business meaning.

Avoid abbreviations unless they are well established in the project.

## 3.5 Controller Standards

Controllers must remain thin.

Example:

```java
@RestController
@RequestMapping("/api/v1/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    @PostMapping
    public ResponseEntity<CustomerResponse> create(
            @Valid @RequestBody CreateCustomerRequest request) {

        CustomerResponse response =
                customerService.createCustomer(request);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(response);
    }
}
```

Controller responsibilities:

- Receive HTTP requests.
- Validate request structures.
- Delegate to application services.
- Return appropriate responses.

Controllers must not:

- Contain complex business logic.
- Execute direct database queries.
- Calculate financial transactions.
- Implement tenant isolation independently.
- Bypass authorization services.

## 3.6 Service Standards

Services implement business operations and application use cases.

Use descriptive method names.

Example:

```java
public interface CustomerService {

    CustomerResponse createCustomer(
            CreateCustomerRequest request);

    CustomerResponse getCustomer(UUID customerId);

    Page<CustomerResponse> getCustomers(
            CustomerFilter filter,
            Pageable pageable);

    CustomerResponse updateCustomer(
            UUID customerId,
            UpdateCustomerRequest request);
}
```

For complex use cases, prefer dedicated application services rather than creating one excessively large service class.

## 3.7 Repository Standards

- Use Spring Data JPA for ordinary persistence.
- Use custom queries for complex database operations.
- Use JDBC for performance-sensitive SQL where justified.
- Keep repositories within their owning modules.
- Avoid exposing repository implementations across modules.
- Include tenant and organization restrictions in appropriate queries.

Do not retrieve entire tables for filtering in application memory.

Use database pagination and indexing.

## 3.8 DTO Standards

Use separate DTOs for:

- Create requests.
- Update requests.
- Search filters.
- Responses.
- Specialized business operations.

Example:

```java
public record CreateCustomerRequest(

    @NotBlank
    String fullName,

    @NotBlank
    String phoneNumber,

    @NotNull
    UUID organizationId

) {}
```

Never expose internal database entities directly through public APIs.

Validate all external input.

---

# 4. FRONTEND DEVELOPMENT STANDARDS

## 4.1 Project Structure

Use a monorepo structure for shared frontend packages.

```text
frontend/
├── apps/
│   ├── admin-portal/
│   ├── customer-portal/
│   └── executive-portal/
│
├── packages/
│   ├── ui/
│   ├── design-tokens/
│   ├── forms/
│   ├── tables/
│   ├── charts/
│   ├── maps/
│   ├── api-client/
│   ├── auth/
│   ├── permissions/
│   ├── organization-context/
│   └── shared-types/
│
├── package.json
└── pnpm-workspace.yaml
```

Use pnpm workspaces unless an existing repository has an established compatible package manager.

## 4.2 Feature Structure

Organize features by business domain.

Example:

```text
features/
└── customers/
    ├── components/
    │   ├── CustomerTable.tsx
    │   ├── CustomerForm.tsx
    │   └── CustomerDetails.tsx
    │
    ├── hooks/
    ├── services/
    ├── schemas/
    ├── types/
    └── index.ts
```

Avoid putting every feature into a single components folder.

## 4.3 Component Standards

Use reusable components with clear responsibilities.

Example:

```tsx
interface StatusBadgeProps {
  status: string;
  variant?: "success" | "warning" | "danger" | "neutral";
}

export function StatusBadge({
  status,
  variant = "neutral",
}: StatusBadgeProps) {
  return (
    <span data-variant={variant}>
      {status}
    </span>
  );
}
```

Components must:

- Have typed props.
- Be reusable where appropriate.
- Support loading and error states where necessary.
- Follow accessibility standards.
- Avoid unnecessary internal business logic.
- Avoid direct database access.
- Avoid hardcoded tenant-specific assumptions.

## 4.4 Data Tables

The shared DataTable should support:

- Server-side pagination.
- Sorting.
- Search.
- Filtering.
- Configurable columns.
- Column visibility.
- Permission-aware actions.
- Empty states.
- Loading states.
- Error states.
- Export functionality where authorized.

Do not load all records into the browser for large datasets.

## 4.5 Forms

Use:

- React Hook Form.
- Zod.
- Shared form components.

Forms should support:

- Validation.
- Error messages.
- Conditional fields.
- Loading states.
- Submission states.
- Reusable sections.
- Configurable field visibility.

Do not duplicate validation rules unnecessarily between forms.

The backend must always repeat critical validation.

## 4.6 API Communication

Keep API calls inside dedicated services or a shared API client.

Example:

```typescript
export interface Customer {
  id: string;
  fullName: string;
  phoneNumber: string;
  status: string;
}

export async function getCustomer(
  id: string
): Promise<Customer> {
  return apiClient.get(`/customers/${id}`);
}
```

Use consistent API error handling.

Do not place business calculations inside UI components.

Use TanStack Query for server-state caching, invalidation and synchronization where appropriate.

## 4.7 Frontend Authorization

Frontend permissions may control:

- Navigation visibility.
- Button visibility.
- Action availability.
- Page accessibility.

However, the backend must independently enforce every protected operation.

Never consider a hidden button sufficient authorization.

---

# 5. MOBILE DEVELOPMENT STANDARDS

The Flutter application is primarily intended for technicians and field operations.

Use feature-oriented architecture.

Recommended structure:

```text
mobile/
└── lib/
    ├── core/
    │   ├── network/
    │   ├── security/
    │   ├── storage/
    │   └── synchronization/
    │
    ├── features/
    │   ├── authentication/
    │   ├── work_orders/
    │   ├── meters/
    │   ├── inspections/
    │   ├── maintenance/
    │   └── profile/
    │
    └── main.dart
```

Follow these rules:

- Keep features independent.
- Use Riverpod for state management.
- Use GoRouter for navigation.
- Use Dio for API communication.
- Store sensitive data securely.
- Support offline operations where required.
- Implement synchronization and retry mechanisms.
- Handle network failures gracefully.
- Avoid duplicating backend business rules.

Field operations must preserve their status and synchronization history.

---

# 6. MULTI-TENANCY DEVELOPMENT STANDARDS

Every tenant-owned business entity must have tenant ownership.

Where organizational ownership applies, it must also have an organization reference.

Example:

```java
@Entity
@Table(name = "customers")
public class Customer {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    private String fullName;

    private String phoneNumber;
}
```

This is illustrative; use consistent base classes or embedded mappings where they improve maintainability.

## Mandatory rules

- Resolve tenant context from authenticated identity.
- Validate tenant membership.
- Validate organization scope.
- Apply tenant-aware queries.
- Apply database isolation policies where appropriate.
- Test cross-tenant access attempts.
- Ensure background jobs carry an explicit, validated tenant context.
- Include tenant context in event contracts where required.
- Never trust client-supplied tenant context without validation.

Avoid unnecessary duplication of tenant-resolution logic across modules.

Use shared infrastructure for tenant context and authorization integration.

---

# 7. ORGANIZATIONAL HIERARCHY STANDARDS

Organizational structures are configurable.

Do not assume fixed national administrative structures.

Use generic organization relationships.

Example:

```text
Organization
-------------
id
tenant_id
parent_id
organization_type_id
name
code
status
```

Organization types define valid hierarchy levels.

Use an appropriate ancestry strategy such as a closure table for efficient descendant queries.

When implementing organization-related features:

- Validate parent-child relationships.
- Prevent invalid hierarchy cycles.
- Validate tenant ownership.
- Enforce organization-level permissions.
- Preserve historical assignments when required.
- Avoid hardcoded level names.

Do not assume that all utilities use the same hierarchy.

---

# 8. AUTHENTICATION AND AUTHORIZATION STANDARDS

Keycloak handles identity authentication.

AquaSense handles dynamic business authorization.

Implement:

- OAuth 2.0 / OpenID Connect.
- JWT validation.
- User-role assignments.
- Role-permission mappings.
- Organizational assignments.
- Tenant membership.
- Resource-level permissions.
- Scope validation.

Use centralized authorization services.

Avoid duplicating permission evaluation rules across controllers.

Every sensitive business operation must be authorized.

Example:

```text
User
  |
  v
Authenticated Identity
  |
  v
Tenant Membership
  |
  v
Role Assignments
  |
  v
Permission Evaluation
  |
  v
Organization Scope
  |
  v
Business Operation
```

Authorization must be applied consistently to API endpoints, service methods, background jobs and event consumers.

---

# 9. DATABASE STANDARDS

## 9.1 Naming

Use snake_case for database identifiers.

Examples:

```text
tenant_id
organization_id
created_at
updated_at
billing_cycle_id
```

Use plural table names consistently.

## 9.2 Primary Keys

Use UUID identifiers where appropriate.

Avoid exposing sequential database IDs unnecessarily through public APIs.

## 9.3 Financial Data

Use NUMERIC/DECIMAL for money.

Never use FLOAT or DOUBLE for financial calculations.

Define currency and precision explicitly.

## 9.4 Timestamps

Use TIMESTAMPTZ for timestamps.

Store timestamps in UTC.

Convert to the user's configured timezone at presentation boundaries.

## 9.5 Indexes

Create indexes for frequently used:

- Tenant filters.
- Organization filters.
- Foreign keys.
- Device identifiers.
- Customer account numbers.
- Billing periods.
- Transaction references.
- Time-series queries.

Avoid creating excessive indexes without query justification.

## 9.6 Migrations

Use Flyway.

Migration naming:

```text
V001__create_tenants.sql
V002__create_organizations.sql
V003__create_users.sql
V004__create_roles.sql
V005__create_customers.sql
```

Rules:

- Never modify applied production migrations.
- Create a new migration for schema changes.
- Review destructive operations carefully.
- Test migrations against a clean database.
- Test upgrades from supported existing schemas.
- Keep migrations small and understandable.

---

# 10. IOT AND TELEMETRY DEVELOPMENT STANDARDS

The smart water meter communicates through the IoT infrastructure.

Use EMQX for MQTT connectivity and Kafka for asynchronous event processing.

## Telemetry responsibilities

The ingestion pipeline must:

1. Authenticate the device.
2. Validate its registration.
3. Validate the message structure.
4. Check message identity and sequence where supported.
5. Detect duplicates.
6. Handle out-of-order messages.
7. Publish valid events.
8. Preserve appropriate raw records.
9. Produce validated business readings.
10. Update device health information.

Do not couple the MQTT implementation directly to billing logic.

Do not use unvalidated raw telemetry for financial calculations.

## Device commands

Every remote command must include:

- Command identifier.
- Device identifier.
- Command type.
- Issuing user or system identity.
- Authorization result.
- Creation timestamp.
- Expiration where applicable.
- Execution status.
- Device acknowledgement.

Possible statuses:

```text
PENDING
SENT
ACKNOWLEDGED
EXECUTED
FAILED
EXPIRED
CANCELLED
```

Use actual device capabilities to determine supported commands.

Never invent device behavior.

---

# 11. BILLING AND FINANCIAL DEVELOPMENT STANDARDS

Financial operations require additional engineering discipline.

## Billing

- Maintain tariff versions.
- Support configurable billing cycles.
- Validate reading eligibility.
- Prevent duplicate invoices.
- Preserve billing history.
- Track adjustments and reversals.
- Make calculations reproducible.

## Payments

- Use idempotency keys.
- Verify external payment notifications.
- Never trust payment success based solely on a client response.
- Maintain transaction references.
- Support reconciliation.
- Record refunds and reversals.
- Maintain an auditable transaction history.

## Financial calculations

Use decimal arithmetic.

Example:

```java
BigDecimal amount = consumption.multiply(rate);

amount = amount.setScale(
    2,
    RoundingMode.HALF_UP
);
```

The rounding method and precision must follow the applicable tariff and accounting requirements.

Do not silently modify completed financial transactions.

---

# 12. API STANDARDS

Use versioned REST APIs.

Example:

```text
/api/v1/customers
/api/v1/meters
/api/v1/readings
/api/v1/billing/invoices
/api/v1/payments
/api/v1/work-orders
```

Use appropriate HTTP methods:

| Method | Purpose |
|---|---|
| GET | Retrieve |
| POST | Create or execute an operation |
| PUT | Replace |
| PATCH | Partial update |
| DELETE | Delete where business rules permit |

All APIs must have:

- Request validation.
- Appropriate status codes.
- Consistent error responses.
- Pagination where needed.
- Authorization.
- Tenant isolation.
- OpenAPI documentation.

Do not expose internal implementation details in API responses.

---

# 13. ERROR HANDLING AND LOGGING

## Backend

Use centralized exception handling.

Distinguish:

- Validation errors.
- Authentication failures.
- Authorization failures.
- Resource-not-found errors.
- Business-rule violations.
- External integration failures.
- Unexpected system errors.

Do not return stack traces or sensitive internal information to clients.

## Logging

Use structured logging.

Include relevant correlation identifiers.

Where appropriate, include:

- Request ID.
- Tenant ID.
- Organization ID.
- User ID.
- Module name.
- Operation name.

Never log:

- Passwords.
- Access tokens.
- Refresh tokens.
- Device secrets.
- Payment credentials.
- Sensitive customer information unnecessarily.

Logs must respect privacy and retention policies.

---

# 14. TESTING STANDARDS

## Backend

Use:

- JUnit 5.
- Mockito.
- Spring Boot Test.
- Testcontainers.

Test:

- Domain logic.
- Application services.
- API endpoints.
- Repository behavior.
- Authorization.
- Tenant isolation.
- Organization scope.
- Billing calculations.
- Payment processing.
- Telemetry validation.
- Event handling.

## Frontend

Use suitable React testing tools and end-to-end testing.

Test:

- Shared components.
- Form validation.
- API integration.
- Permission-based visibility.
- Error states.
- Critical user workflows.

## Mobile

Test:

- State management.
- Offline workflows.
- Synchronization.
- API communication.
- Field operation workflows.

## Infrastructure

Test:

- Container startup.
- Database migrations.
- Health checks.
- Service integration.
- Backup restoration.

Never claim that tests passed unless they were executed.

---

# 15. SECURITY DEVELOPMENT STANDARDS

Follow secure development practices.

Mandatory requirements:

- Validate all input.
- Enforce backend authorization.
- Prevent cross-tenant access.
- Protect sensitive configuration.
- Use secure communication.
- Validate uploaded files.
- Apply rate limiting.
- Protect authentication sessions.
- Use safe database queries.
- Avoid exposing secrets.
- Audit sensitive operations.
- Review dependencies for vulnerabilities.

Use environment variables or approved secret-management infrastructure.

Never commit actual credentials into Git.

Provide `.env.example` files containing placeholders only.

---

# 16. CODE QUALITY STANDARDS

Code must be:

- Readable.
- Consistent.
- Modular.
- Testable.
- Documented where necessary.
- Maintainable.

Avoid:

- Giant service classes.
- Deeply nested conditionals.
- Duplicate code.
- Unnecessary abstractions.
- Uncontrolled shared state.
- Circular dependencies.
- Unused dependencies.
- Dead code.
- Silent exception handling.

Prefer clear and explicit implementations.

Use comments to explain why complex logic exists, not merely repeat what the code does.

---

# 17. DOCUMENTATION STANDARDS

Maintain documentation for:

- Architecture.
- Module responsibilities.
- Database entities.
- API contracts.
- Security.
- Integration events.
- Deployment.
- Environment variables.
- Development setup.

Update documentation when implementation changes materially.

All new modules must document their:

- Purpose.
- Responsibilities.
- Dependencies.
- Exposed interfaces.
- Events.
- Security requirements.

---

# 18. DEVELOPMENT ENVIRONMENTS

Maintain separate configurations for:

```text
development
testing
staging
production
```

Never use production credentials or data in development.

Use Docker Compose for local infrastructure.

Use Kubernetes for production orchestration.

Configuration must be externalized.

Do not commit secrets.

Provide health checks for application services.

---

# 19. GIT AND CODE REVIEW STANDARDS

Use descriptive commit messages.

Suggested format:

```text
feat(customer): implement customer registration

fix(billing): prevent duplicate invoice generation

refactor(organization): improve hierarchy resolution

test(authorization): add tenant isolation tests

docs(api): update customer API documentation
```

Do not commit or push changes unless authorized.

Do not overwrite existing uncommitted user work.

Keep pull requests focused on one feature or logical change.

Review:

- Business correctness.
- Security.
- Data integrity.
- Test coverage.
- Module boundaries.
- Documentation.

---

# 20. DEFINITION OF DONE

A feature is considered complete when all applicable requirements are satisfied.

- [ ] Requirements are understood.
- [ ] Implementation follows approved architecture.
- [ ] Business logic is implemented.
- [ ] API integration works.
- [ ] Database migrations are included where required.
- [ ] Tenant isolation is enforced.
- [ ] Organization-level authorization is enforced.
- [ ] Input validation exists.
- [ ] Error handling exists.
- [ ] Audit requirements are satisfied.
- [ ] Automated tests are implemented.
- [ ] Relevant tests have been executed.
- [ ] Application builds successfully.
- [ ] No known regression remains.
- [ ] Documentation is updated.
- [ ] Limitations are documented.

A frontend screen without working backend integration is not a completed feature.

A backend endpoint without appropriate authorization is not a completed feature.

A financial operation without data integrity and auditability is not a completed feature.

---

# 21. FINAL DEVELOPMENT PRINCIPLE

Every AquaSense implementation must prioritize:

1. Correctness.
2. Security.
3. Data integrity.
4. Tenant isolation.
5. Maintainability.
6. Reusability.
7. Scalability.
8. Testability.
9. Operational reliability.

Do not prioritize rapid code generation over engineering quality.

Build components and modules that can be maintained and extended over many years.

The ultimate goal is a reliable national Smart Water Management ERP, not merely a collection of working screens.

**END OF DEVELOPMENT GUIDE**
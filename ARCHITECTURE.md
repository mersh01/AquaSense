# AquaSense — System Architecture

**Document:** `ARCHITECTURE.md`  
**Project:** AquaSense Smart Water Management ERP  
**Architecture style:** Modular Monolith + Event-Driven Integration  
**Deployment model:** Multi-Tenant SaaS  
**Target scale:** National  
**Status:** Proposed Architecture Baseline

---

# 1. Purpose

This document defines the high-level technical architecture of AquaSense.

AquaSense is a smart water management platform that connects physical water metering devices, telemetry infrastructure, customer services, utility operations, financial management, and national-level reporting into one integrated system.

The architecture must support:

- National-scale deployment.
- Multiple water utilities and organizations.
- Configurable organizational hierarchies.
- Multi-tenant SaaS operation.
- Real-time and historical meter data.
- Customer and utility management.
- Water consumption monitoring and billing.
- Role-based and attribute-based access control.
- Integration with external payment and government systems.
- Future expansion without major architectural restructuring.

This document establishes architectural direction. Detailed implementation rules are defined in `dev-guide.md` and `AGENTS.md`.

# 2. Architectural Decisions

| Area | Decision |
|---|---|
| Deployment | Multi-tenant SaaS |
| Backend | Java 21 + Spring Boot |
| Initial backend structure | Modular monolith |
| Module boundaries | Domain-driven design + Spring Modulith |
| Frontend | Next.js + React + TypeScript |
| Mobile | Flutter |
| Primary database | PostgreSQL |
| Geospatial data | PostGIS |
| Telemetry transport | MQTT through EMQX |
| Event streaming | Apache Kafka when justified by workload |
| Cache | Redis |
| Authentication | Keycloak |
| Authorization | Dynamic RBAC + ABAC |
| Object storage | S3-compatible storage / MinIO |
| Containerization | Docker |
| Production orchestration | Kubernetes |
| Monitoring | Prometheus + Grafana + OpenTelemetry |
| Database migrations | Flyway |
| API documentation | OpenAPI |

These technologies form the proposed baseline. Infrastructure components should be introduced according to actual workload, operational requirements, and deployment capacity rather than all being mandatory for the first development phase.

# 3. High-Level Architecture

AquaSense is divided into six major architectural layers:

1. Client Applications
2. API and Application Layer
3. Business Modules
4. IoT and Event Processing
5. Data and Storage
6. Infrastructure and Operations

```mermaid
flowchart TB
    subgraph CLIENTS["Client Applications"]
        ADMIN["Administration Portal"]
        CUSTOMER["Customer Portal"]
        EXEC["Management Dashboard"]
        MOBILE["Flutter Mobile App"]
    end

    subgraph API["API and Application Layer"]
        GATEWAY["API Gateway / Ingress"]
        AUTH["Keycloak Authentication"]
        BACKEND["Spring Boot Application"]
    end

    subgraph MODULES["AquaSense Business Modules"]
        ORG["Organization and Tenant"]
        IAM["Identity and Access"]
        CUSTOMER_M["Customer Management"]
        DEVICE["Device Management"]
        METER["Meter Reading"]
        BILL["Billing and Tariffs"]
        PAYMENT["Payments"]
        INVENTORY["Inventory"]
        GIS["GIS and Network"]
        TICKET["Support and Maintenance"]
        REPORT["Analytics and Reporting"]
        NOTIFY["Notifications"]
    end

    subgraph IOT["IoT Infrastructure"]
        MQTT["EMQX MQTT Broker"]
        INGEST["Telemetry Ingestion"]
        KAFKA["Kafka Event Streaming"]
    end

    subgraph DATA["Data Layer"]
        PG["PostgreSQL + PostGIS"]
        TS["Time-Series Storage"]
        REDIS["Redis"]
        OBJECT["S3 / MinIO"]
    end

    CLIENTS --> GATEWAY
    GATEWAY --> AUTH
    GATEWAY --> BACKEND
    BACKEND --> MODULES

    MQTT --> INGEST
    INGEST --> KAFKA
    KAFKA --> METER
    METER --> TS

    MODULES --> PG
    MODULES --> REDIS
    MODULES --> OBJECT
```

# 4. Application Architecture

## 4.1 Modular Monolith

The core ERP should initially be implemented as a modular monolith using Spring Boot and Spring Modulith.

A modular monolith provides:

- A single primary backend deployment.
- Clear boundaries between business modules.
- Shared transaction management where appropriate.
- Lower infrastructure complexity than an early microservices architecture.
- The ability to extract independently deployable services when justified.

Modules must communicate through well-defined interfaces and documented application events.

One module must not directly modify another module's internal database tables or bypass its business rules.

For service-area assignments, the customer module defines the lookup it needs in `customer.api.ServiceBoundaryQueryApi`. GIS implements it using its own tenant-scoped repository and returns only the boundary and organization IDs. Customer validates the organization subtree and manages assignment history. This keeps the module dependency one-way (GIS depends on the customer API) while allowing GIS to synchronize connection locations.

## 4.2 Backend Module Structure

Proposed structure:

```text
aquasense-backend/
├── src/main/java/com/aquasense/
│   ├── AquaSenseApplication.java
│   │
│   ├── shared/
│   │   ├── config/
│   │   ├── exception/
│   │   ├── security/
│   │   ├── tenant/
│   │   ├── events/
│   │   └── utilities/
│   │
│   ├── modules/
│   │   ├── organization/
│   │   ├── identity/
│   │   ├── customer/
│   │   ├── device/
│   │   ├── metering/
│   │   ├── billing/
│   │   ├── payment/
│   │   ├── inventory/
│   │   ├── gis/
│   │   ├── maintenance/
│   │   ├── notification/
│   │   └── reporting/
│   │
│   └── infrastructure/
│       ├── messaging/
│       ├── storage/
│       ├── integrations/
│       └── monitoring/
│
└── src/test/
```

Each business module should own its business rules and expose only the interfaces required by other modules.

Example internal structure:

```text
billing/
├── api/
├── application/
├── domain/
└── infrastructure/
```

### Module responsibilities

| Module | Responsibility |
|---|---|
| Organization | Tenants, organizational structures and service areas |
| Identity | Users, role assignments and authorization policies |
| Customer | Customer accounts, connections and service information |
| Device | Smart meter registration, provisioning and lifecycle |
| Metering | Meter readings, consumption and validation |
| Billing | Tariffs, billing periods, invoices and adjustments |
| Payment | Payment processing, reconciliation and refunds |
| Inventory | Meter stock, spare parts and equipment |
| GIS | Geographic assets, service areas and network mapping |
| Maintenance | Faults, work orders and field maintenance |
| Notification | SMS, email, push and system notifications |
| Reporting | Dashboards, operational reports and analytics |

# 5. Multi-Tenant SaaS Architecture

AquaSense must support multiple water utilities through one SaaS platform.

## 5.1 Tenant Model

A tenant represents an independently managed SaaS customer or organization.

A tenant must not automatically be treated as the same thing as a region, zone, woreda, or utility office.

The final relationship between tenants, utilities, and organizational units must be defined by business requirements.

Conceptual model:

```text
AquaSense Platform
│
├── Tenant A
│   ├── Organization
│   │   ├── Regional Office
│   │   ├── Zone Office
│   │   └── Service Centers
│   ├── Users
│   ├── Customers
│   ├── Devices
│   └── Billing Data
│
├── Tenant B
│   ├── Organization
│   ├── Users
│   ├── Customers
│   ├── Devices
│   └── Billing Data
│
└── Platform Administration
```

This is a conceptual example, not a mandatory fixed hierarchy.

## 5.2 Tenant Isolation

Every tenant-owned record must have an explicit tenant ownership relationship.

The application must enforce tenant context in:

- Authentication and authorization.
- API requests.
- Database access.
- Background jobs.
- Event processing.
- File storage.
- Reporting and analytics.

Cross-tenant access must be denied by default.

The database isolation strategy must be formally selected through an Architecture Decision Record (ADR). Options include:

1. Shared database and shared schema with tenant identifiers.
2. Separate schema per tenant.
3. Separate database per tenant.

The selected strategy must consider security, operational cost, performance, backup, migration, and customer isolation requirements.

## 5.3 Tenant Context

Tenant context must be resolved and validated on the server.

Never trust a tenant ID supplied by a client without checking the authenticated user's authorization.

Background jobs and asynchronous events must carry validated tenant context.

# 6. Configurable Organization Hierarchy

The organizational structure must be dynamic.

Do not hardcode organizational levels such as:

- Region
- Zone
- Woreda
- City
- Sub-city
- District
- Branch

Different utilities may have different structures.

Instead, AquaSense should provide configurable organization levels and relationships.

Conceptual example:

```text
Tenant
  └── Organization
       ├── Level 1: Region
       │    ├── Level 2: Zone
       │    │    ├── Level 3: Woreda
       │    │    │    └── Level 4: Service Center
       │
       └── Another configurable structure
```

The organization module should support:

- Configurable organizational levels.
- Parent-child relationships.
- Organizational units.
- Organizational attributes.
- Active and inactive units.
- Effective dates where historical structure matters.
- Assignment of users and responsibilities.
- Organizational scope for authorization.
- Service-area relationships.

Organizational structure should be stored as data, not represented through hardcoded database columns.

# 7. Identity and Authorization Architecture

## 7.1 Authentication

Keycloak is responsible for:

- User authentication.
- Password policies.
- Multi-factor authentication.
- Session management.
- OpenID Connect integration.
- Token issuance.

## 7.2 Application Authorization

AquaSense must implement dynamic authorization.

Authorization should combine:

**RBAC — Role-Based Access Control**

Defines what actions a user can perform through assigned roles and permissions.

**ABAC — Attribute-Based Access Control**

Uses contextual attributes such as:

- Tenant.
- Organization.
- Assigned service area.
- Resource ownership.
- Data classification.
- User assignment.
- Resource status.

Example:

A billing officer may have permission to generate invoices but only within their assigned organizational scope.

## 7.3 Authorization Enforcement

Every protected operation must be checked by the backend.

Frontend route protection is only a usability feature and must never replace backend authorization.

Permission changes must take effect according to a defined cache invalidation and session policy. Frequently changing business permissions should not depend exclusively on long-lived token claims.

# 8. IoT and Smart Meter Architecture

The IoT architecture connects physical water meters to AquaSense.

The hardware and communication protocol must be based on the actual meter design and its supported communication capabilities.

## 8.1 IoT Components

| Component | Responsibility |
|---|---|
| Smart Water Meter | Measures water consumption |
| Communication Module | Transfers meter data |
| MQTT Broker | Receives device messages |
| Device Registry | Identifies and manages registered devices |
| Ingestion Service | Validates incoming telemetry |
| Event Processing | Processes and distributes readings |
| Metering Module | Stores and evaluates readings |
| Alert Service | Detects abnormal conditions |

## 8.2 Telemetry Data Flow

```mermaid
flowchart TD
    METER["Smart Water Meter"]
    NETWORK["Communication Network"]
    MQTT["EMQX MQTT Broker"]
    AUTH["Device Authentication"]
    INGEST["Telemetry Ingestion"]
    VALIDATE["Validate Payload"]
    EVENT["Publish Meter Event"]
    STORAGE["Store Reading"]
    RULES["Consumption and Alert Rules"]
    ERP["ERP Modules and Dashboards"]

    METER --> NETWORK
    NETWORK --> MQTT
    MQTT --> AUTH
    AUTH --> INGEST
    INGEST --> VALIDATE
    VALIDATE --> EVENT
    EVENT --> STORAGE
    EVENT --> RULES
    STORAGE --> ERP
    RULES --> ERP
```

## 8.3 Telemetry Processing Requirements

The ingestion pipeline must support:

- Device authentication.
- Payload validation.
- Device identification.
- Duplicate message detection.
- Timestamp validation.
- Offline device handling.
- Delayed message processing.
- Invalid reading detection.
- Retry and failure handling.
- Device communication monitoring.

Telemetry must be designed for idempotent processing. Duplicate messages must not create duplicate consumption or billing records.

## 8.4 Device Command Management

Where the hardware supports remote commands, AquaSense should maintain a device-command lifecycle.

Example:

```text
CREATED
  ↓
QUEUED
  ↓
SENT
  ↓
ACKNOWLEDGED
  ↓
COMPLETED
```

Failure, timeout, cancellation, and retry states must also be supported.

Commands must be authorized, auditable, and restricted to supported device capabilities.

# 9. Data Architecture

## 9.1 Primary Database

PostgreSQL is the primary transactional database.

PostGIS supports geographic information, including:

- Utility service areas.
- Customer locations.
- Meter locations.
- Distribution network assets.
- Maintenance locations.

## 9.2 Time-Series Data

Meter readings can produce large volumes of time-series data.

The storage strategy should support:

- Time-based partitioning.
- Efficient time-range queries.
- Retention policies.
- Historical aggregation.
- Data archival.
- Consumption analytics.

PostgreSQL partitioning should be evaluated first. TimescaleDB may be introduced if measured workloads justify its operational and technical requirements.

## 9.3 Redis

Redis may be used for:

- Frequently accessed configuration.
- Session-related caching where appropriate.
- Temporary data.
- Rate limiting.
- Distributed coordination.
- Short-lived computed results.

Redis must not become the authoritative store for financial or meter-reading records.

## 9.4 Object Storage

S3-compatible storage or MinIO should store:

- Customer documents.
- Attachments.
- Meter photographs.
- Reports.
- Exported files.
- Supporting evidence.

Database records should store object metadata and references rather than large binary files.

# 10. Billing and Financial Architecture

Billing must be treated as a critical financial domain.

The billing module should manage:

- Tariff definitions.
- Customer billing accounts.
- Billing periods.
- Meter reading selection.
- Consumption calculations.
- Invoice generation.
- Adjustments.
- Penalties where applicable.
- Payment status.
- Reconciliation.
- Refunds.

## 10.1 Billing Flow

```mermaid
flowchart TD
    READING["Validated Meter Readings"]
    CONSUMPTION["Calculate Consumption"]
    TARIFF["Apply Effective Tariff"]
    INVOICE["Generate Invoice"]
    PAYMENT["Receive Payment"]
    VERIFY["Verify Payment"]
    RECON["Reconcile"]
    ACCOUNT["Update Customer Account"]

    READING --> CONSUMPTION
    CONSUMPTION --> TARIFF
    TARIFF --> INVOICE
    INVOICE --> PAYMENT
    PAYMENT --> VERIFY
    VERIFY --> RECON
    RECON --> ACCOUNT
```

## 10.2 Financial Integrity

Financial operations must use decimal arithmetic rather than floating-point arithmetic.

The system must provide:

- Immutable financial transaction records.
- Idempotent payment processing.
- Audit trails.
- Payment reconciliation.
- Explicit adjustment records.
- Transaction references.
- Defined invoice and payment state transitions.

Tariff policies, taxes, rounding rules, billing cycles, and payment-provider integrations require formal business decisions before implementation.

# 11. Frontend Architecture

The web platform should use Next.js, React, and TypeScript.

The frontend should be organized around reusable components and business features.

Proposed structure:

```text
aquasense-web/
├── apps/
│   └── admin/
│
├── packages/
│   ├── ui/
│   ├── api-client/
│   ├── auth/
│   ├── forms/
│   ├── tables/
│   ├── charts/
│   ├── organization/
│   ├── utilities/
│   └── types/
│
└── package.json
```

The initial application can provide different dashboards and workflows based on user permissions. Separate deployable portals should only be introduced when they provide a clear operational or product benefit.

Shared components should include reusable:

- Data tables.
- Dynamic forms.
- Filters.
- Search interfaces.
- Organization selectors.
- Permission-aware actions.
- Dashboards.
- Charts.
- Notification components.
- File upload components.

Components should be reusable without becoming overly generic or hiding business-specific behavior.

# 12. Mobile Architecture

Flutter should be used for mobile applications.

Mobile capabilities may include:

- Customer account access.
- Consumption history.
- Billing information.
- Payment status.
- Notifications.
- Technician assignments.
- Field inspections.
- Meter installation and maintenance.
- Meter photographs and supporting evidence.

Offline capabilities should be designed for field operations where network connectivity is unreliable.

Synchronization must handle duplicate submissions, conflicting changes, and delayed uploads.

# 13. Event-Driven Architecture

Business modules should use application events for decoupled internal communication.

Kafka may be used for distributed event streaming, particularly for high-volume telemetry and workloads that require independent consumers.

Example events:

```text
DeviceRegistered
MeterReadingReceived
MeterReadingValidated
ConsumptionCalculated
InvoiceGenerated
PaymentReceived
PaymentReconciled
MaintenanceRequested
DeviceOfflineDetected
```

Events should have:

- Unique event identifiers.
- Event type and schema version.
- Tenant context.
- Aggregate or resource identifier.
- Event timestamp.
- Correlation identifier.

Important event delivery must use reliable publishing patterns, such as the transactional outbox where appropriate.

Consumers must be idempotent.

# 14. API Architecture

AquaSense should expose REST APIs using consistent conventions.

API requirements:

- Versioned endpoints.
- Consistent response structures.
- Standard error formats.
- Pagination.
- Filtering and sorting.
- Input validation.
- Authentication and authorization.
- Rate limiting.
- OpenAPI documentation.

Example:

```text
/api/v1/organizations
/api/v1/customers
/api/v1/devices
/api/v1/meters/readings
/api/v1/billing/invoices
/api/v1/payments
/api/v1/maintenance/work-orders
/api/v1/reports
```

Internal module APIs should remain separate from public external API contracts.

# 15. Security Architecture

Security must be implemented at every architectural layer.

## 15.1 Application Security

- Keycloak-based authentication.
- Backend authorization enforcement.
- Dynamic RBAC and ABAC.
- Tenant isolation.
- Secure password and session policies.
- Input validation.
- Protection against common web vulnerabilities.
- Secure file uploads.
- API rate limiting.

## 15.2 IoT Security

- Unique device identity.
- Per-device credentials or certificates where supported.
- Secure communication.
- Device authorization.
- Credential rotation and revocation.
- Message validation.
- Replay and duplicate protection.
- Auditable remote commands.

## 15.3 Data Security

- Encryption in transit.
- Encryption at rest.
- Secrets management.
- Database access controls.
- Backup protection.
- Tenant-aware file access.
- Sensitive-data minimization.

## 15.4 Auditability

The system should record important operations, including:

- User and role changes.
- Permission changes.
- Organization changes.
- Meter configuration changes.
- Billing adjustments.
- Payment operations.
- Device commands.
- Administrative actions.

Audit records must identify the actor, action, target, timestamp, tenant, and relevant change details.

# 16. Infrastructure and Deployment

## 16.1 Deployment Model

AquaSense is designed as a multi-tenant SaaS platform.

Production infrastructure should support:

- Containerized applications.
- Horizontal scaling.
- Load balancing.
- Centralized configuration.
- Managed secrets.
- Database backups.
- Monitoring and alerting.
- Centralized logging.
- Disaster recovery.

## 16.2 Production Deployment

Kubernetes is the proposed production orchestration platform when deployment scale and operational capacity justify it.

Conceptual deployment:

```mermaid
flowchart TB
    USERS["Users and Devices"]
    DNS["DNS / Load Balancer"]
    INGRESS["Kubernetes Ingress"]

    subgraph K8S["Kubernetes Cluster"]
        WEB["Next.js Application"]
        API["Spring Boot Application"]
        IOT["IoT Ingestion Workers"]
        WORKERS["Background Workers"]
        MQTT["EMQX"]
    end

    subgraph DATA["Data Services"]
        PG["PostgreSQL"]
        REDIS["Redis"]
        KAFKA["Kafka"]
        STORAGE["Object Storage"]
    end

    MON["Monitoring and Logging"]

    USERS --> DNS
    DNS --> INGRESS
    INGRESS --> WEB
    INGRESS --> API
    USERS --> MQTT

    API --> PG
    API --> REDIS
    API --> STORAGE
    MQTT --> IOT
    IOT --> KAFKA
    KAFKA --> WORKERS
    WORKERS --> PG

    K8S --> MON
    DATA --> MON
```

The diagram is logical, not a final infrastructure specification. Some services may be managed outside Kubernetes.

## 16.3 Environment Separation

Maintain separate environments:

- Local development.
- Automated testing.
- Staging.
- Production.

Production credentials and data must never be copied into development environments without approved protection and sanitization.

# 17. Scalability and Performance

The architecture must support growth in:

- Tenants.
- Users.
- Customers.
- Smart meters.
- Telemetry messages.
- Billing transactions.
- Reports.
- Geographic coverage.

Scalability measures include:

- Stateless API instances.
- Database indexing.
- Time-series partitioning.
- Asynchronous processing.
- Background workers.
- Caching.
- Efficient pagination.
- Read replicas where justified.
- Workload-specific service extraction.

Performance targets and expected meter-message throughput must be established through load testing and real hardware measurements.

# 18. Reliability and Disaster Recovery

The platform should provide:

- Automated database backups.
- Tested restoration procedures.
- Service health checks.
- Retry policies.
- Failure isolation.
- Dead-letter handling for failed events.
- Monitoring and alerting.
- Defined recovery objectives.

Recovery Point Objective (RPO) and Recovery Time Objective (RTO) must be established as operational requirements.

# 19. Observability

Use:

- Prometheus for metrics.
- Grafana for dashboards.
- OpenTelemetry for distributed traces.
- Centralized structured logging.

Important monitoring areas:

- API availability and latency.
- Database performance.
- Tenant usage.
- MQTT connection counts.
- Device online/offline status.
- Telemetry processing delays.
- Event queue lag.
- Failed billing jobs.
- Payment integration failures.
- Background job health.

Logs must not expose passwords, tokens, credentials, or unnecessary personal information.

# 20. Architecture Evolution

The system should begin with clear modular boundaries.

A module may become an independent service when there is a measurable reason, such as:

- Independent scaling requirements.
- Different availability requirements.
- Separate release cycles.
- Resource-intensive processing.
- Operational isolation.
- Clear ownership boundaries.

Potential future independently deployable components include:

- IoT ingestion.
- Telemetry processing.
- Notification delivery.
- Reporting and analytics.
- External payment integrations.

Do not extract services merely to increase the number of deployments.

# 21. Architecture Decision Records

Significant technical decisions must be documented as ADRs.

Proposed ADR topics:

| ADR | Decision |
|---|---|
| ADR-001 | Multi-tenant database isolation strategy |
| ADR-002 | Configurable organization hierarchy model |
| ADR-003 | Authentication and dynamic authorization design |
| ADR-004 | IoT communication protocol and device identity |
| ADR-005 | Telemetry storage and retention |
| ADR-006 | Modular monolith and module boundaries |
| ADR-007 | Event streaming infrastructure |
| ADR-008 | Billing and tariff calculation model |
| ADR-009 | Production deployment topology |
| ADR-010 | API versioning and integration strategy |

Each ADR should contain:

- Context.
- Problem.
- Options considered.
- Decision.
- Consequences.
- Status.

# 22. Open Architectural Questions

The following decisions must be confirmed before their related implementation is finalized:

1. **Tenant ownership:** Does each tenant represent a water utility, a regional utility, or another contractual SaaS customer?
2. **Organization structure:** What organizational structures must the first deployment support?
3. **Meter communication:** Which communication protocols and payload formats does the existing hardware support?
4. **Telemetry volume:** How frequently will meters transmit readings, and how many meters are expected?
5. **Billing policy:** What tariffs, billing cycles, taxes, and rounding rules apply?
6. **Payment integration:** Which payment providers and reconciliation interfaces are required?
7. **Data residency:** Are there government or customer requirements for where data is hosted?
8. **Availability:** What are the required uptime, RPO, and RTO targets?
9. **Deployment operations:** Who will operate the production infrastructure and manage database backups?
10. **Integration:** Which existing government, utility, GIS, and financial systems must be connected?

These questions should be resolved through requirements gathering and ADRs rather than assumptions embedded in code.

# 23. Final Architectural Principles

All AquaSense development must follow these principles:

1. Design for national scale, but introduce infrastructure according to measured needs.
2. Keep business modules independent and clearly bounded.
3. Use a modular monolith as the initial core ERP architecture.
4. Treat tenant isolation as a fundamental security requirement.
5. Make organizational hierarchy configurable.
6. Enforce authorization on the backend.
7. Treat meter telemetry as an independently scalable workload.
8. Preserve financial and metering data integrity.
9. Prefer reusable components with clear responsibilities.
10. Use event-driven communication where it improves reliability and decoupling.
11. Document significant decisions through ADRs.
12. Never sacrifice security or data integrity for development speed.

**This document is the high-level architecture baseline for AquaSense.** Detailed implementation standards belong in `dev-guide.md`, project-wide AI coding instructions in `AGENTS.md`, and security-specific requirements in `SECURITY.md`.
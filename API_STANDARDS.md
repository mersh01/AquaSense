AquaSense — API Standards
Document: API_STANDARDS.md
Project: AquaSense Smart Water Management ERP
Backend: Java 21 + Spring Boot
API Style: RESTful APIs + Event-Driven Integration
Authentication: Keycloak / OAuth 2.0 / OpenID Connect
Documentation: OpenAPI
Deployment: Multi-Tenant SaaS
Target Scale: National
Status: Proposed API Standards Baseline

1. Purpose
This document defines the mandatory API design, implementation, security, documentation, and integration standards for AquaSense.
All APIs must be:
Consistent.
Secure.
Tenant-aware.
Organization-aware.
Predictable.
Versioned.
Scalable.
Documented.
Testable.
Maintainable.
Reusable.
Backward-compatible where required.
These standards apply to:
Backend REST APIs.
Web application integrations.
Mobile application integrations.
Smart meter integrations.
External payment providers.
Government and utility integrations.
Internal service integrations.
Webhooks.
Asynchronous events.
All developers and AI coding agents must follow this document when creating or modifying APIs.
2. API Architecture
AquaSense uses different communication mechanisms depending on the workload.
Communication type
Technology
Purpose
REST API
Spring MVC
Business operations
Authentication
OAuth 2.0 / OIDC
Identity and authentication
IoT communication
MQTT / EMQX
Smart meter telemetry
Internal events
Spring Modulith Events
Module communication
Distributed events
Apache Kafka, when justified
High-volume asynchronous processing
Webhooks
HTTPS
External system notifications
API documentation
OpenAPI
API contracts
Real-time updates
SSE or WebSocket
Live monitoring where required

REST is the default communication mechanism for frontend and external business applications.
MQTT is the proposed smart meter communication mechanism, subject to confirmation of the actual hardware protocol.
Do not introduce additional communication protocols without a clear technical or business requirement.
3. High-Level API Architecture
flowchart TB
    WEB[Web Application]
    MOBILE[Mobile Application]
    EXTERNAL[External Systems]
    METER[Smart Water Meters]

    GATEWAY[API Gateway / Ingress]
    AUTH[Keycloak]
    API[Spring Boot REST APIs]
    POLICY[Authorization and Tenant Context]
    MODULES[Business Modules]
    DB[PostgreSQL]
    MQTT[EMQX MQTT Broker]
    INGEST[Telemetry Ingestion]
    EVENTS[Event Processing]

    WEB --> GATEWAY
    MOBILE --> GATEWAY
    EXTERNAL --> GATEWAY

    WEB --> AUTH
    MOBILE --> AUTH

    GATEWAY --> API
    API --> POLICY
    POLICY --> MODULES
    MODULES --> DB

    METER --> MQTT
    MQTT --> INGEST
    INGEST --> EVENTS
    EVENTS --> MODULES
The API gateway must not replace application-level authorization.
4. API Base URL and Versioning
4.1 Base URL
Production example:
https://api.aquasense.example/api/v1
Local development example:
http://localhost:8080/api/v1
Actual domains must be configured through environment-specific settings.
Never hardcode production URLs in application code.
4.2 API Versioning
Use URI-based major versioning.
/api/v1/customers
/api/v1/devices
/api/v1/invoices
Introduce a new major version when a breaking contract change is unavoidable.
/api/v2/customers
Non-breaking additions should remain within the existing version.
4.3 Breaking Changes
Breaking changes include:
Removing response fields.
Renaming existing fields.
Changing field data types.
Changing required request fields.
Changing endpoint behavior incompatibly.
Removing supported endpoints.
Changing established authorization semantics.
Breaking changes require:
Architecture review.
Updated OpenAPI documentation.
Migration guidance.
Consumer communication.
A documented deprecation period.
5. REST API Naming Conventions
5.1 Resource Naming
Use:
Lowercase URLs.
Plural resource names.
Hyphens for multi-word resources.
Nouns for resources.
Consistent naming across modules.
Correct examples:
/api/v1/customers
/api/v1/service-connections
/api/v1/organization-units
/api/v1/meter-readings
/api/v1/tariff-plans
/api/v1/work-orders
/api/v1/payment-transactions
Avoid:
/api/v1/getCustomers
/api/v1/createCustomer
/api/v1/customer_list
/api/v1/GetAllDevices
5.2 Resource Identifiers
Use UUID identifiers for business resources.
GET /api/v1/customers/{customerId}
GET /api/v1/devices/{deviceId}
GET /api/v1/invoices/{invoiceId}
UUIDs are identifiers, not security controls.
Every resource access must still enforce authorization and tenant ownership.
5.3 Nested Resources
Use nested resources when the parent-child relationship is meaningful.
GET /api/v1/customers/{customerId}/accounts
GET /api/v1/devices/{deviceId}/installations
GET /api/v1/invoices/{invoiceId}/items
GET /api/v1/organization-units/{unitId}/children
Avoid deeply nested URLs.
Use filters or direct resource endpoints for complex relationships.
6. HTTP Method Standards
Method
Purpose
Example
GET
Retrieve resources
GET /customers
POST
Create resources or initiate operations
POST /customers
PUT
Replace a complete resource representation
PUT /customers/{id}
PATCH
Partially update a resource
PATCH /customers/{id}
DELETE
Delete an eligible resource
DELETE /customers/{id}

GET requests must not modify business state.
DELETE must not be used to remove historical financial records, validated meter readings, or protected audit records.
Use explicit lifecycle operations where business history must be preserved.
7. Business Action Endpoints
Some ERP operations cannot be represented as ordinary CRUD operations.
Use explicit action endpoints for meaningful business transitions.
Examples:
POST /api/v1/devices/{id}/activate
POST /api/v1/devices/{id}/decommission
POST /api/v1/invoices/{id}/approve
POST /api/v1/invoices/{id}/cancel
POST /api/v1/payments/{id}/reconcile
POST /api/v1/work-orders/{id}/assign
POST /api/v1/work-orders/{id}/complete
Business actions must:
Validate the current resource state.
Verify the required permission.
Verify tenant ownership.
Verify organizational scope.
Apply domain business rules.
Execute transactionally where required.
Generate audit records.
Prevent duplicate execution where necessary.
Do not expose unrestricted status updates that bypass business workflows.
8. HTTP Status Codes
Use standard HTTP status codes consistently.
Successful responses
Status
Meaning
200 OK
Successful retrieval or operation
201 Created
Resource successfully created
202 Accepted
Asynchronous operation accepted
204 No Content
Successful operation without response body

Client errors
Status
Meaning
400 Bad Request
Malformed request
401 Unauthorized
Missing or invalid authentication
403 Forbidden
Insufficient permission
404 Not Found
Resource unavailable or not visible
405 Method Not Allowed
Unsupported HTTP method
409 Conflict
Duplicate resource or business-state conflict
412 Precondition Failed
Failed concurrency precondition
413 Content Too Large
Request exceeds allowed size
415 Unsupported Media Type
Unsupported request format
422 Unprocessable Content
Valid request format but invalid business data
429 Too Many Requests
Rate limit exceeded

Server errors
Status
Meaning
500 Internal Server Error
Unexpected server failure
502 Bad Gateway
Invalid upstream response
503 Service Unavailable
Temporary service unavailability
504 Gateway Timeout
Upstream timeout

Never return HTTP 200 for failed business operations merely to simplify frontend handling.
For resources outside the caller's authorized scope, use a consistent resource-concealment policy to avoid exposing resource existence.
9. Request and Response Standards
9.1 Content Types
Default request and response content type:
Content-Type: application/json
Accept: application/json
Error responses:
Content-Type: application/problem+json
File uploads may use:
Content-Type: multipart/form-data
9.2 JSON Naming
Use camelCase for JSON properties.
{
  "customerNumber": "CUS-000001",
  "fullName": "Example Customer",
  "customerType": "RESIDENTIAL",
  "phoneNumber": "+251900000000"
}
Database columns remain snake_case.
Do not expose database naming conventions directly through API contracts.
9.3 Single Resource Response
Return the resource representation directly.
{
  "id": "018f0000-0000-7000-8000-000000000001",
  "customerNumber": "CUS-000001",
  "fullName": "Example Customer",
  "customerType": "RESIDENTIAL",
  "status": "ACTIVE",
  "createdAt": "2027-01-01T10:30:00Z"
}
Do not introduce unnecessary response wrappers containing redundant success flags and HTTP status values.
9.4 Resource Creation
A successful creation request should return:
HTTP/1.1 201 Created
Location: /api/v1/customers/{customerId}
The response body should contain the created resource representation where useful.
9.5 Collection Response
Use a consistent collection response structure.
{
  "data": [
    {
      "id": "018f0000-0000-7000-8000-000000000001",
      "customerNumber": "CUS-000001",
      "fullName": "Example Customer",
      "status": "ACTIVE"
    }
  ],
  "pagination": {
    "page": 0,
    "size": 20,
    "totalElements": 1250,
    "totalPages": 63,
    "hasNext": true
  }
}
9.6 Empty Collections
Return an empty collection instead of null.
{
  "data": [],
  "pagination": {
    "page": 0,
    "size": 20,
    "totalElements": 0,
    "totalPages": 0,
    "hasNext": false
  }
}
10. Data Type Standards
Data type
API representation
Identifier
UUID string
Date
ISO 8601 date
Timestamp
ISO 8601 timestamp
Boolean
true or false
Financial amount
Decimal string
Precise measurement
Decimal string
Currency
ISO 4217 currency code
Status
Documented enum string
Collection
JSON array
Optional value
Null or omitted according to contract

10.1 Date and Time
Use UTC timestamps for system events.
{
  "createdAt": "2027-01-01T10:30:00Z",
  "measuredAt": "2027-01-01T10:25:00Z",
  "receivedAt": "2027-01-01T10:30:00Z"
}
Use date-only values for calendar-based business dates.
{
  "issueDate": "2027-01-01",
  "dueDate": "2027-01-31"
}
Tenant-specific time zones must be considered when calculating billing periods and business deadlines.
10.2 Financial Values
Use decimal strings to preserve precision across Java, JavaScript, and mobile clients.
{
  "subtotal": "450.00",
  "taxAmount": "67.50",
  "totalAmount": "517.50",
  "currencyCode": "ETB"
}
Backend financial calculations must use BigDecimal.
For existing v1 endpoints, send `Accept: application/vnd.aquasense.decimal+json, application/json;q=0.9` to request BigDecimal response values as plain decimal strings. Integer counts remain numbers. Default `application/json` retains numeric values for existing consumers. This negotiation does not change request JSON, CSV exports or stored values.
10.3 Water Measurements
Use explicit measurement units.
{
  "readingValue": "1250.750000",
  "readingUnit": "m3"
}
Never assume that all hardware devices use the same measurement unit.
11. Error Response Standards
Use RFC 9457 Problem Details for HTTP APIs.
Spring Boot's ProblemDetail should be used as the standard implementation mechanism.
11.1 Standard Error Response
{
  "type": "https://api.aquasense.example/problems/resource-not-found",
  "title": "Resource not found",
  "status": 404,
  "detail": "The requested customer is unavailable.",
  "instance": "/api/v1/customers/example-id",
  "code": "CUSTOMER_NOT_FOUND",
  "traceId": "example-trace-id"
}
11.2 Validation Error Response
{
  "type": "https://api.aquasense.example/problems/validation-error",
  "title": "Validation failed",
  "status": 422,
  "detail": "One or more request fields are invalid.",
  "code": "VALIDATION_ERROR",
  "traceId": "example-trace-id",
  "errors": [
    {
      "field": "fullName",
      "code": "REQUIRED",
      "message": "Full name is required."
    },
    {
      "field": "phoneNumber",
      "code": "INVALID_FORMAT",
      "message": "Phone number format is invalid."
    }
  ]
}
11.3 Error Codes
Error codes must be stable and machine-readable.
Examples:
VALIDATION_ERROR
AUTHENTICATION_REQUIRED
ACCESS_DENIED
TENANT_ACCESS_DENIED
ORGANIZATION_SCOPE_DENIED
CUSTOMER_NOT_FOUND
DEVICE_NOT_FOUND
DUPLICATE_CUSTOMER_NUMBER
DEVICE_ALREADY_INSTALLED
INVALID_DEVICE_STATE
INVALID_METER_READING
BILLING_PERIOD_CLOSED
INVOICE_ALREADY_GENERATED
PAYMENT_VERIFICATION_FAILED
INSUFFICIENT_STOCK
RATE_LIMIT_EXCEEDED
INTERNAL_SERVER_ERROR
External error responses must not reveal sensitive internal authorization or resource information.
11.4 Centralized Exception Handling
Implement centralized exception handling using:
@RestControllerAdvice
@ExceptionHandler
ProblemDetail
Controllers must not independently invent error response structures.
Never expose:
Stack traces.
SQL statements.
Database credentials.
Internal service credentials.
Access tokens.
Sensitive customer information.
12. Pagination Standards
All potentially large collection endpoints must support pagination.
12.1 Offset Pagination
Default parameters:
GET /api/v1/customers?page=0&size=20
Proposed defaults:
Parameter
Default
Limit
page
0
Non-negative
size
20
Maximum 100

Use zero-based page indexing consistently.
12.2 Cursor Pagination
Use cursor-based pagination for high-volume or continuously changing datasets.
Examples:
Meter readings.
Telemetry events.
Audit logs.
Large transaction histories.
GET /api/v1/meter-readings?limit=100&cursor=opaque-cursor
Example response:
{
  "data": [],
  "pagination": {
    "limit": 100,
    "nextCursor": "opaque-next-cursor",
    "hasNext": true
  }
}
Cursors must be opaque, validated, and bound to the relevant query and authorization context.
Do not require expensive total-count queries for high-volume telemetry endpoints.
13. Filtering and Searching
13.1 Filtering
Use query parameters for supported filters.
GET /api/v1/customers?status=ACTIVE
GET /api/v1/devices?status=ACTIVE
GET /api/v1/invoices?status=UNPAID
GET /api/v1/work-orders?priority=HIGH
13.2 Multiple Filters
GET /api/v1/customers?status=ACTIVE&customerType=RESIDENTIAL
13.3 Search
Use a consistent search parameter.
GET /api/v1/customers?search=example
GET /api/v1/devices?search=METER-001
Searchable fields must be documented per endpoint.
Current v1 list endpoints accept the additive query parameter `q` for text search, including customers, service connections, devices, invoices, work orders, inventory items, stock locations, serial units and service boundaries. Existing callers that omit `q` keep the previous unfiltered page.
13.4 Date Range Filtering
GET /api/v1/meter-readings?from=2027-01-01T00:00:00Z&to=2027-02-01T00:00:00Z
Use inclusive start and exclusive end boundaries for time ranges.
13.5 Organization Filtering
GET /api/v1/customers?organizationUnitId={unitId}&includeDescendants=true
Organization filters must never expand access beyond the caller's authorized scope.
13.6 Dynamic Filters
For advanced reporting and complex searches, a validated structured filter request may be introduced.
Do not expose arbitrary SQL, unrestricted database column names, or executable query expressions to clients.
14. Sorting Standards
Use a consistent sorting parameter.
GET /api/v1/customers?sort=createdAt,desc
Multiple sort fields:
GET /api/v1/customers?sort=fullName,asc&sort=id,asc
Requirements:
Allow only documented sortable fields.
Validate sort directions.
Provide deterministic default ordering.
Include a stable tie-breaker for paginated results.
Reject unsupported sorting parameters.
15. Authentication Standards
Keycloak is responsible for authentication.
AquaSense APIs operate as OAuth 2.0 resource servers.
15.1 Authorization Header
For bearer-token clients:
Authorization: Bearer <access-token>
15.2 Authentication Flows
Client
Recommended flow
Next.js web application
Authorization Code with PKCE and secure server-side session
Flutter mobile application
Authorization Code with PKCE
Machine-to-machine integration
Client Credentials
Smart water meter
Dedicated device identity
External webhook
Provider-specific authenticated signature

Do not use the OAuth password grant or implicit grant for new integrations.
15.3 Token Validation
Validate:
Token signature.
Issuer.
Audience.
Expiration.
Not-before time.
Required authentication context.
Business permissions must be evaluated by AquaSense authorization services.
Never trust role names supplied directly by a client.
16. Multi-Tenant API Standards
Every tenant-owned API must operate within a validated tenant context.
16.1 Tenant Selection
For users belonging to multiple tenants, use an explicit tenant selection mechanism.
Proposed header:
X-Tenant-ID: <tenant-uuid>
This header represents a requested tenant context, not proof of authorization.
The backend must validate the user's active membership and permission to access that tenant.
16.2 Tenant Resolution
The backend must:
Authenticate the caller.
Resolve the requested tenant.
Verify active tenant membership.
Verify tenant status.
Establish transaction-scoped tenant context.
Evaluate business permissions.
Evaluate resource ownership and organizational scope.
Execute the operation.
16.3 Tenant Ownership
Tenant-owned resource creation requests must not allow clients to assign arbitrary tenant ownership.
The backend must derive ownership from the validated tenant context.
16.4 Platform Administration
Platform-level APIs must be explicitly separated.
Examples:
/api/v1/platform/tenants
/api/v1/platform/tenant-onboarding
/api/v1/platform/system-health
Platform administration must not automatically grant unrestricted access to tenant business data.
Cross-tenant operations require explicit permissions and auditing.
17. Dynamic Authorization Standards
AquaSense uses RBAC combined with ABAC.
Every protected operation must evaluate:
Identity
    + Tenant Membership
    + Permission
    + Organization Scope
    + Resource Ownership
    + Business Policy
    = Authorization Decision
17.1 Permission Naming
Use stable permission identifiers.
customer.read
customer.create
customer.update

device.read
device.register
device.install

metering.read
metering.validate

billing.read
billing.generate
billing.approve

payment.read
payment.reconcile

organization.manage
role.manage
Permission definitions must correspond to implemented backend capabilities.
Administrators may dynamically configure roles and assignments, but creating an arbitrary permission name must not automatically grant access to an operation.
17.2 Backend Enforcement
Use centralized authorization services integrated with Spring Security.
Conceptual example:
@PreAuthorize("@authorizationService.hasPermission('customer.read')")
Method-level checks must be complemented by resource-level and organization-level checks.
A permission to read customers does not imply permission to read every customer.
17.3 Organization Scope
Support configurable scopes such as:
Assigned organizational unit.
Assigned unit and descendants.
Explicitly assigned resources.
Assigned service area.
Entire tenant, where authorized.
Own customer account.
Do not hardcode region, zone, woreda, or branch-specific authorization logic.
17.4 Permission Discovery
Provide a current-user context endpoint.
GET /api/v1/me
GET /api/v1/me/tenants
GET /api/v1/me/permissions
GET /api/v1/me/organization-units
The frontend may use this information for navigation and action visibility.
The backend remains the authoritative authorization boundary.
18. Request Validation
Use Jakarta Bean Validation and domain-level validation.
Example:
public record CreateCustomerRequest(

    @NotBlank
    @Size(max = 200)
    String fullName,

    @NotNull
    CustomerType customerType,

    @Size(max = 30)
    String phoneNumber,

    @Email
    @Size(max = 255)
    String email

) {}
Validation must occur at multiple levels:
Request structure validation.
Field validation.
Business rule validation.
Authorization validation.
Database constraint validation.
Never depend exclusively on frontend validation.
Reject unsupported writable fields according to the endpoint contract.
19. DTO and API Contract Standards
Never expose JPA entities directly through REST APIs.
Use dedicated request and response DTOs.
Example:
CreateCustomerRequest
UpdateCustomerRequest
CustomerResponse
CustomerSummaryResponse
CustomerSearchRequest
Benefits:
Prevents accidental sensitive-data exposure.
Avoids uncontrolled entity serialization.
Separates database models from public contracts.
Supports API versioning.
Improves validation.
Prevents unintended field updates.
Use Java records for immutable DTOs where appropriate.
MapStruct may be used for repetitive object mapping when it provides a clear benefit.
Business logic must not be implemented inside DTO mapping code.
20. Backend API Implementation Structure
Each business module should follow the established modular architecture.
customer/
├── api/
│   ├── CustomerController.java
│   ├── request/
│   ├── response/
│   └── mapper/
│
├── application/
│   ├── CustomerService.java
│   ├── command/
│   └── query/
│
├── domain/
│   ├── Customer.java
│   ├── CustomerRepository.java
│   └── CustomerPolicy.java
│
└── infrastructure/
    ├── persistence/
    └── integration/
20.1 Controller Responsibilities
Controllers must:
Accept requests.
Validate request DTOs.
Delegate to application services.
Return documented HTTP responses.
Controllers must not:
Contain complex business logic.
Directly manipulate repositories.
Bypass authorization.
Manage cross-module transactions independently.
Implement billing calculations.
20.2 Application Service Responsibilities
Application services must:
Coordinate use cases.
Enforce authorization.
Validate tenant and organization context.
Apply business rules.
Manage transaction boundaries.
Publish appropriate business events.
20.3 Repository Responsibilities
Repositories must:
Provide controlled persistence access.
Respect tenant context.
Use safe database queries.
Support required filtering and pagination.
Preserve data integrity.
21. Idempotency Standards
Critical operations must support safe retries.
Examples:
Payment initiation.
Payment callbacks.
Invoice generation.
Bulk imports.
Meter reading ingestion.
Device commands.
Inventory transactions.
Use an idempotency key where appropriate.
Idempotency-Key: <unique-operation-key>
Requirements:
Scope keys by tenant, caller, and operation.
Associate keys with a request fingerprint.
Prevent concurrent duplicate execution.
Return the original result for a valid repeated request.
Reject reuse of a key with different request data.
Define retention periods.
Preserve financial and operational consistency.
A repeated request must not create duplicate invoices, payments, readings, or device commands.
22. Concurrency Control
Prevent accidental overwrites when multiple users modify the same resource.
Use optimistic locking where appropriate.
Possible mechanisms:
JPA @Version.
HTTP ETag.
If-Match request headers.
Example:
ETag: "7"
Update request:
If-Match: "7"
If the resource has changed, return an appropriate conflict or precondition error.
Financial allocation, inventory movement, and other critical operations may require stronger transactional concurrency controls.
23. Bulk Operations
Large ERP systems require controlled bulk operations.
Examples:
POST /api/v1/customers/imports
POST /api/v1/devices/imports
POST /api/v1/billing-runs
POST /api/v1/reports/exports
Bulk operations must:
Validate every record.
Enforce tenant ownership.
Enforce organizational scope.
Define atomic or partial-success behavior.
Prevent duplicate processing.
Provide progress tracking.
Produce detailed result summaries.
Generate audit records.
Apply configurable workload limits.
Large operations must run asynchronously.

Customer import (`POST /api/v1/customers/import` for JSON and `POST /api/v1/customers/import/csv` for raw CSV) accepts up to 200 rows. Both require `customer.create`. If any parsed row includes a connection, the entire request also requires `connection.create`; missing permission returns 403 before any row is written. Empty connection columns do not require that permission. Existing organization scope checks still apply to each connection.

After request validation and authorization, each row commits independently. `failedRowCount` counts unsuccessful rows (`submittedCount - successCount`); `errorCount` counts individual entries in `errors`, which may exceed `failedRowCount`. `rowIndex` is zero-based and excludes the CSV header.
24. Asynchronous Job APIs
Long-running operations should return HTTP 202 Accepted.
Example:
POST /api/v1/billing-runs
Response:
{
  "jobId": "018f0000-0000-7000-8000-000000000002",
  "status": "QUEUED",
  "statusUrl": "/api/v1/jobs/018f0000-0000-7000-8000-000000000002"
}
Job status endpoint:
GET /api/v1/jobs/{jobId}
Example response:
{
  "id": "018f0000-0000-7000-8000-000000000002",
  "type": "BILLING_RUN",
  "status": "RUNNING",
  "progress": {
    "total": 10000,
    "processed": 6500,
    "successful": 6450,
    "failed": 50
  }
}
Supported job states:
QUEUED
RUNNING
COMPLETED
PARTIALLY_COMPLETED
FAILED
CANCELLED
Job access must respect tenant ownership and authorization.
25. Core API Endpoint Catalog
The following endpoint groups establish the proposed API surface.
25.1 Platform and Tenants
GET    /api/v1/platform/tenants
POST   /api/v1/platform/tenants
GET    /api/v1/platform/tenants/{id}
PATCH  /api/v1/platform/tenants/{id}
POST   /api/v1/platform/tenants/{id}/activate
POST   /api/v1/platform/tenants/{id}/suspend

GET    /api/v1/tenant/settings
PATCH  /api/v1/tenant/settings
PATCH merges only supplied fields within each settings section. A supplied field replaces its value, including nested objects. Omitted fields are preserved. Null sections and tenant changes to `quotas` are rejected. Null quota limits mean unlimited.
`general.paymentSandboxCallbackSecret` is write-only. Settings responses and tenant exports omit it. Deploy the backend before clients that send partial sections.
25.2 Organization
GET    /api/v1/organization-levels
POST   /api/v1/organization-levels

GET    /api/v1/organization-units
POST   /api/v1/organization-units
GET    /api/v1/organization-units/{id}
PATCH  /api/v1/organization-units/{id}

GET    /api/v1/organization-units/{id}/children
GET    /api/v1/organization-units/{id}/ancestors
GET    /api/v1/organization-units/{id}/descendants
POST   /api/v1/organization-units/{id}/move
Hierarchy modifications must prevent circular relationships and unauthorized scope changes.
25.3 Identity and Authorization
GET    /api/v1/users
POST   /api/v1/users
GET    /api/v1/users/{id}
PATCH  /api/v1/users/{id}

GET    /api/v1/roles
POST   /api/v1/roles
PATCH  /api/v1/roles/{id}

GET    /api/v1/permissions
GET    /api/v1/roles/{id}/permissions
PUT    /api/v1/roles/{id}/permissions

GET    /api/v1/users/{id}/role-assignments
POST   /api/v1/users/{id}/role-assignments
DELETE /api/v1/users/{id}/role-assignments/{assignmentId}
Role management must prevent unauthorized privilege delegation.
25.4 Customers and Accounts
GET    /api/v1/customers
POST   /api/v1/customers
GET    /api/v1/customers/{id}
PATCH  /api/v1/customers/{id}

GET    /api/v1/customers/{id}/accounts
POST   /api/v1/customers/{id}/accounts

GET    /api/v1/customer-accounts/{id}
GET    /api/v1/customers/{id}/service-connections
GET    /api/v1/customers/{id}/invoices
25.5 Service Connections
GET    /api/v1/service-connections
POST   /api/v1/service-connections
GET    /api/v1/service-connections/{id}
PATCH  /api/v1/service-connections/{id}

GET    /api/v1/service-connections/{id}/installations
GET    /api/v1/service-connections/{id}/consumption
25.6 Device Management
GET    /api/v1/device-models
POST   /api/v1/device-models

GET    /api/v1/devices
POST   /api/v1/devices
GET    /api/v1/devices/{id}
PATCH  /api/v1/devices/{id}

POST   /api/v1/devices/{id}/provision
POST   /api/v1/devices/{id}/activate
POST   /api/v1/devices/{id}/decommission

GET    /api/v1/devices/{id}/installations
POST   /api/v1/device-installations
POST   /api/v1/device-installations/{id}/remove
25.7 Metering and Consumption
GET    /api/v1/meter-readings
GET    /api/v1/meter-readings/{id}

GET    /api/v1/devices/{id}/readings
GET    /api/v1/devices/{id}/latest-reading

GET    /api/v1/consumption-records
GET    /api/v1/consumption-records/{id}

GET    /api/v1/meter-alerts
POST   /api/v1/meter-alerts/{id}/acknowledge
Validated readings must not be directly overwritten through generic update endpoints.
25.8 Billing and Tariffs
GET    /api/v1/tariff-plans
POST   /api/v1/tariff-plans
GET    /api/v1/tariff-plans/{id}

GET    /api/v1/tariff-plans/{id}/versions
POST   /api/v1/tariff-plans/{id}/versions

GET    /api/v1/billing-periods
POST   /api/v1/billing-periods
POST   /api/v1/billing-periods/{id}/close

GET    /api/v1/billing-runs
POST   /api/v1/billing-runs

GET    /api/v1/invoices
GET    /api/v1/invoices/{id}
POST   /api/v1/invoices/{id}/approve
POST   /api/v1/invoices/{id}/adjustments
25.9 Payments
GET    /api/v1/payments
POST   /api/v1/payments
GET    /api/v1/payments/{id}

GET    /api/v1/payments/{id}/allocations
POST   /api/v1/payments/{id}/allocations

POST   /api/v1/payments/{id}/reconcile
POST   /api/v1/payments/{id}/refunds
Payment status must be determined through verified financial workflows.
Provider statement matching compares settled payments by tenant, provider, reference, currency and amount. Statement currency defaults to the utility currency when omitted. Supply a three-letter code and a positive amount with at most two fractional digits. A different currency produces `CURRENCY_MISMATCH` without linking the payment or converting funds; the internal payment remains unmatched in the covered period. Unmatched payments include `currencyCode`.
25.10 Inventory
GET    /api/v1/inventory-items
POST   /api/v1/inventory-items

GET    /api/v1/stock-locations
POST   /api/v1/stock-locations

GET    /api/v1/stock-balances
GET    /api/v1/stock-movements
POST   /api/v1/stock-movements

POST   /api/v1/stock-transfers

Implemented inventory count routes:
POST   /api/v1/inventory/stock-counts/{sessionId}/lines
POST   /api/v1/inventory/stock-counts/{sessionId}/submit

Stock counts accept zero or positive quantities. Movements require positive quantities. Both accept at most 16 integer digits and 4 fractional digits; excess precision returns 400.
Submitting a non-empty count closes it immediately if every line matches. Differences require independent review. A manager authorized for the stock location can resubmit a previously submitted all-match count to close it without changing `submittedAt` or posting a movement. Pending or reviewed variances cannot be bypassed by resubmission.
25.11 Maintenance
GET    /api/v1/maintenance-requests
POST   /api/v1/maintenance-requests

GET    /api/v1/work-orders
POST   /api/v1/work-orders
GET    /api/v1/work-orders/{id}

POST   /api/v1/work-orders/{id}/assign
POST   /api/v1/work-orders/{id}/start
POST   /api/v1/work-orders/{id}/complete
POST   /api/v1/work-orders/{id}/cancel
25.12 GIS
GET    /api/v1/geographic-assets
POST   /api/v1/geographic-assets

GET    /api/v1/service-boundaries
POST   /api/v1/service-boundaries

GET    /api/v1/maps/devices
GET    /api/v1/maps/service-connections
25.13 Reporting
GET    /api/v1/reports
GET    /api/v1/reports/{id}

GET    /api/v1/analytics/customers
GET    /api/v1/analytics/devices
GET    /api/v1/analytics/consumption
GET    /api/v1/analytics/billing
GET    /api/v1/analytics/payments

POST   /api/v1/reports/exports
25.14 Notifications and Audit
GET    /api/v1/notifications
POST   /api/v1/notifications/{id}/read

GET    /api/v1/notification-preferences
PATCH  /api/v1/notification-preferences

GET    /api/v1/audit-logs
GET    /api/v1/audit-logs/{id}
This catalog is an initial design, not a requirement to generate every endpoint immediately.
26. Smart Meter Integration Standards
Smart meter communication must be isolated from ordinary user-facing REST APIs.
The telemetry integration must be based on the existing hardware's actual capabilities.
26.1 Telemetry Contract
A proposed normalized telemetry representation:
{
  "schemaVersion": 1,
  "messageId": "example-message-id",
  "deviceId": "METER-000001",
  "sequenceNumber": 10245,
  "measuredAt": "2027-01-01T10:25:00Z",
  "reading": {
    "value": "1250.750000",
    "unit": "m3"
  },
  "deviceHealth": {
    "batteryPercentage": 87
  }
}
This is an illustrative normalized server-side contract, not a confirmed firmware payload.
Hardware-specific adapters must translate actual device messages into the normalized representation.
26.2 Telemetry Requirements
Authenticate every device.
Resolve device ownership through the device registry.
Validate payload schemas.
Validate measurement units.
Preserve measurement and reception timestamps.
Detect duplicate messages.
Handle delayed and out-of-order readings.
Quarantine invalid messages.
Apply ingestion limits.
Monitor processing failures.
Do not trust tenant identifiers provided inside device payloads.
26.3 MQTT Communication
If supported by the hardware, MQTT must use:
TLS.
Per-device authentication.
Restricted topic permissions.
Documented message schemas.
Appropriate delivery guarantees.
Device credential revocation.
Connection monitoring.
The final MQTT contract must be documented separately in IOT_PROTOCOL.md.
26.4 Remote Device Commands
Where supported, remote commands must use dedicated, authorized workflows.
Commands affecting physical water supply must be disabled by default until approved operational safety requirements are implemented.
Requirements include:
Explicit device capability validation.
Strong authorization.
Approval workflows where required.
Command expiration.
Audit records.
Acknowledgement tracking.
Safe failure handling.
Verified physical-state feedback where supported.
The API must distinguish between a command being accepted, delivered, acknowledged, and successfully executed.
27. Event-Driven Integration Standards
Internal business modules should communicate through documented application interfaces and domain events.
Use Spring Modulith for internal application events.
Use Kafka for distributed event streaming when workload or reliability requirements justify it.
27.1 Event Naming
Use past-tense business event names.
CustomerRegistered
DeviceRegistered
MeterInstalled
MeterReadingReceived
MeterReadingValidated
ConsumptionCalculated
InvoiceGenerated
PaymentVerified
PaymentReconciled
WorkOrderCompleted
27.2 Event Envelope
{
  "eventId": "018f0000-0000-7000-8000-000000000003",
  "eventType": "MeterReadingValidated",
  "eventVersion": 1,
  "tenantId": "018f0000-0000-7000-8000-000000000004",
  "aggregateType": "MeterReading",
  "aggregateId": "018f0000-0000-7000-8000-000000000005",
  "occurredAt": "2027-01-01T10:30:00Z",
  "correlationId": "example-correlation-id",
  "payload": {
    "deviceId": "METER-000001",
    "readingValue": "1250.750000",
    "readingUnit": "m3"
  }
}
27.3 Event Reliability
Critical events must support:
Transactional publication.
Durable delivery.
Idempotent consumers.
Controlled retries.
Dead-letter handling.
Schema versioning.
Correlation identifiers.
Tenant context validation.
Processing observability.
Do not assume exactly-once delivery guarantees across independent systems.
Design consumers to tolerate repeated delivery.
28. Webhook Standards
Webhooks support integration with external systems.
Examples:
Payment provider callbacks.
External utility notifications.
Government system integrations.
Approved partner notifications.
Proposed inbound endpoint structure:
POST /api/v1/webhooks/payments/{provider}
Requirements:
Authenticate the sending provider.
Verify provider-supported signatures.
Validate timestamps where supported.
Prevent replay and duplicate processing.
Validate payload schemas.
Record processing results.
Apply provider-specific response requirements.
Protect sensitive financial information.
Webhook processing must be idempotent.
A successful callback must not be accepted as proof of payment unless it satisfies the provider's verified integration contract.
29. External Integration Standards
External systems must integrate through dedicated API contracts.
Each integration must define:
Authentication mechanism.
Authorized permissions.
Tenant scope.
Request and response schemas.
Timeout policy.
Retry policy.
Rate limits.
Idempotency behavior.
Error handling.
Data ownership.
Audit requirements.
Versioning strategy.
Use adapter interfaces to isolate external provider implementations.
Example:
PaymentProvider
├── ProviderAAdapter
├── ProviderBAdapter
└── SandboxPaymentAdapter
Do not embed provider-specific logic throughout core business modules.
External integration failures must not silently corrupt internal business state.
30. File Upload and Download APIs
Files should be stored in S3-compatible object storage.
Proposed endpoints:
POST   /api/v1/files
GET    /api/v1/files/{id}
GET    /api/v1/files/{id}/download
DELETE /api/v1/files/{id}
Requirements:
Validate file size.
Validate actual file content.
Verify tenant ownership.
Verify resource access.
Apply malware scanning where required.
Use private storage.
Generate short-lived download URLs where appropriate.
Record relevant audit events.
Apply retention policies.
Large uploads may use authorized direct-to-object-storage workflows.
A file must not become publicly accessible merely because its identifier is known.
31. GIS API Standards
Geographic APIs should use GeoJSON where appropriate.
Example:
{
  "type": "Feature",
  "geometry": {
    "type": "Point",
    "coordinates": [38.75, 9.03]
  },
  "properties": {
    "deviceId": "METER-000001",
    "status": "ACTIVE"
  }
}
Use WGS 84 coordinates for GeoJSON.
Coordinate order:
longitude, latitude
GIS endpoints must support:
Geographic bounding boxes.
Organization filters.
Service-area filters.
Pagination or clustering.
Tenant isolation.
Appropriate location-data access controls.
Do not return millions of geographic features in one response.
32. Real-Time API Standards
Use Server-Sent Events for one-directional live updates where appropriate.
Potential use cases:
Device status updates.
Telemetry monitoring.
Job progress.
Operational alerts.
Dashboard updates.
WebSocket may be introduced when genuine bidirectional communication is required.
Real-time connections must:
Authenticate the user.
Validate tenant context.
Enforce subscription-level authorization.
Revalidate access when permissions change.
Apply connection limits.
Support reconnection.
Avoid exposing unauthorized event streams.
Real-time communication must not become an alternative path around REST API security.
33. Caching Standards
Caching may be implemented using Redis or appropriate HTTP caching mechanisms.
Potentially cacheable resources:
Reference data.
Tenant settings.
Organization hierarchy.
Approved configuration.
Permission evaluations with controlled invalidation.
Cache keys must include relevant isolation context.
aquasense:{tenantId}:{resourceType}:{resourceId}
Authorization-sensitive caches must also include relevant user, scope, or policy-version information.
Do not share private tenant responses through public caches.
Financial records and authoritative meter readings must not depend on stale cached values.
34. API Performance Standards
All APIs must be designed for national-scale usage.
Requirements:
Paginate large collections.
Avoid N+1 database queries.
Use appropriate indexes.
Avoid unnecessary database round trips.
Limit response sizes.
Use asynchronous processing for heavy operations.
Apply request timeouts.
Monitor slow endpoints.
Protect transactional workloads from expensive reporting.
Proposed initial performance targets:
Metric
Proposed target
Standard read API p95 latency
300 ms
Standard write API p95 latency
500 ms
Standard collection page size
20 records
Maximum standard page size
100 records
Initial availability objective
99.9% monthly

These are provisional engineering targets, not verified production guarantees.
Final targets must be established through workload analysis, hardware measurements, infrastructure capacity, and contractual requirements.
35. Rate Limiting and Resource Protection
Rate limiting must consider:
Authenticated user.
Tenant.
Device.
Integration client.
Endpoint sensitivity.
Workload cost.
When a request exceeds the permitted limit:
HTTP/1.1 429 Too Many Requests
Retry-After: 30
Apply appropriate limits to:
Authentication operations.
Public endpoints.
Search operations.
Report exports.
Bulk imports.
Device ingestion.
Payment integrations.
Real-time connections.
Rate limits must be configurable and based on actual usage requirements.
One tenant must not be able to exhaust shared resources and significantly degrade service for other tenants.
36. Internationalization and Localization
AquaSense must support multilingual clients.
The API should accept language preferences using:
Accept-Language: en
Potential supported languages include:
en
am
om
Additional languages may be configured according to product requirements.
Requirements:
Stable machine-readable error codes.
Localized human-readable messages.
Configurable tenant language preferences.
Unicode support.
Tenant-aware date and currency presentation.
Separation of translated labels from stable identifiers.
Do not translate enum values, permission codes, or resource identifiers.

Published catalogs:
- `GET /api/v1/translations?language=am` requires authentication and `X-Tenant-ID`. Lookup order is tenant translation, platform pack, then English. Responses include a version and ETag.
- `GET /api/v1/translations/languages` lists the tenant languages.
- `GET /api/v1/public/translations?language=en` is unauthenticated, rate-limited, and returns only `public.*` keys for login and registration.
- `GET /api/v1/public/languages` is unauthenticated, rate-limited, and lists enabled platform languages.
- `GET /api/v1/users/me` includes `preferredLanguage`. `PATCH /api/v1/users/me` accepts `{ "preferredLanguage": "am" }` and rejects unknown or disabled platform languages.
- Error responses keep `detail` and add `message` with the same text, plus a stable `code` and a `parameters` object.
- SMS and system alert text use the recipient language: saved profile language, then `Accept-Language` for OTP, then the tenant default, then English.
- The mobile app uses the same keys, ships bundled English, and caches published catalogs for offline use.
- `translation.manage` is granted to `TENANT_ADMIN`. Platform packs are shared and read-only to tenants.
- Admin APIs under `/api/v1/translations/admin/**` require `translation.manage`. They add or disable languages, search and edit drafts, import or export UTF-8 CSV/JSON, report completion, and publish. Unknown keys, HTML, and missing or changed `{placeholders}` are rejected.
37. Shared Frontend API Integration
All web applications should use a centralized API client.
Proposed structure:
packages/
└── api-client/
    ├── generated/
    ├── client/
    ├── authentication/
    ├── errors/
    ├── pagination/
    ├── query-keys/
    ├── hooks/
    └── types/
The shared API client must handle:
Base URL configuration.
Authentication.
Tenant selection.
Request headers.
Standard error parsing.
Pagination.
Request cancellation.
Correlation identifiers.
Controlled retries.
Response typing.
Use generated TypeScript types from OpenAPI where practical.
TanStack Query is recommended for server-state management.
Do not create independent API clients for every feature.
Do not automatically retry non-idempotent financial or operational requests without an appropriate retry contract.
38. Shared Backend API Components
Reusable backend components should include:
shared/
├── api/
│   ├── pagination/
│   ├── filtering/
│   ├── sorting/
│   └── error/
├── security/
├── tenant/
├── validation/
├── idempotency/
├── audit/
└── observability/
Shared components may provide:
Pagination contracts.
Filter validation.
Error handling.
Tenant context resolution.
Authorization interfaces.
Audit utilities.
Idempotency infrastructure.
Correlation identifiers.
Common validation rules.
Avoid creating generic CRUD controllers or repositories that bypass domain-specific business rules.
Reuse infrastructure and conventions, not unrelated business logic.
39. OpenAPI Documentation
Every REST endpoint must be documented using OpenAPI.
Use Springdoc OpenAPI or another compatible OpenAPI implementation.
Proposed development documentation endpoints:
/v3/api-docs
/swagger-ui/index.html
Production API documentation exposure must follow security policy.
Each endpoint must document:
Purpose.
Operation identifier.
Request parameters.
Request body.
Response schema.
HTTP status codes.
Error responses.
Authentication requirements.
Permission requirements.
Pagination behavior.
Filtering behavior.
Idempotency requirements.
Relevant examples.
OpenAPI definitions must be version-controlled or generated reproducibly.
40. API Contract Management
The API contract is a shared agreement between backend, frontend, mobile, and external consumers.
Requirements:
Maintain one authoritative contract per API version.
Generate frontend types from the contract where appropriate.
Validate API schemas in CI.
Detect breaking changes.
Maintain realistic request and response examples.
Update documentation with implementation changes.
AI coding agents must inspect existing API contracts before creating new endpoints.
Do not independently redefine shared response formats or duplicate existing endpoints.
41. Observability Standards
Every API request should be traceable.
Use:
OpenTelemetry.
Structured logging.
Prometheus metrics.
Grafana dashboards.
Distributed trace identifiers.
Support standard trace propagation where appropriate.
Example headers:
traceparent: <trace-context>
X-Request-ID: <request-id>
Monitor:
Request volume.
Response latency.
Error rates.
Authentication failures.
Authorization failures.
Tenant workload.
Database query duration.
External integration latency.
Job execution time.
Telemetry processing delay.
Avoid unbounded high-cardinality metric labels.
Never log complete access tokens, passwords, payment credentials, or unnecessary personal data.
42. Health and Operational APIs
Use Spring Boot Actuator for operational health monitoring.
Examples:
/actuator/health
/actuator/health/liveness
/actuator/health/readiness
/actuator/prometheus
Operational endpoints must be restricted appropriately.
Public health responses must not expose sensitive infrastructure details.
Distinguish between:
Liveness: whether the application process is functioning.
Readiness: whether the application can accept traffic.
Dependency health: whether required services are available.
43. API Security Requirements
All APIs must comply with SECURITY.md.
Mandatory requirements:
HTTPS in production.
Authentication where required.
Backend authorization.
Tenant isolation.
Organization scope enforcement.
Input validation.
Safe database access.
Rate limiting.
Secure error responses.
Sensitive-data protection.
Audit logging.
Secure file handling.
Verified external callbacks.
Appropriate CORS and CSRF protection.
API security must be enforced consistently across REST, asynchronous jobs, webhooks, events, and real-time connections.
44. API Testing Standards
Every endpoint must include appropriate automated tests.
Recommended tools:
Tool
Purpose
JUnit 5
Unit and integration tests
Mockito
Controlled dependency mocking
MockMvc
Spring MVC API testing
Testcontainers
Real infrastructure integration tests
REST Assured
API integration testing
WireMock
External integration simulation
Playwright
Frontend end-to-end testing
k6
Performance and load testing

44.1 Required Test Scenarios
For protected business APIs, verify:
Successful authorized operation.
Missing authentication.
Invalid authentication.
Insufficient permissions.
Unauthorized tenant access.
Unauthorized organization access.
Invalid request data.
Missing resource.
Duplicate operation.
Invalid business-state transition.
Pagination and filtering.
Concurrency conflicts where applicable.
Consistent error responses.
44.2 Contract Testing
Verify:
Request schemas.
Response schemas.
Documented status codes.
Backward compatibility.
Generated client compatibility.
Required fields.
Error contracts.
44.3 Integration Testing
Use realistic infrastructure where appropriate:
PostgreSQL.
Keycloak.
Redis.
MQTT broker.
Kafka, when introduced.
Object storage.
Do not rely exclusively on mocked tests for tenant isolation, financial integrity, or telemetry reliability.
45. API Deprecation Policy
Deprecated endpoints must remain documented during the approved migration period.
Deprecation communication should include:
Affected endpoint.
Reason for deprecation.
Replacement endpoint.
Migration instructions.
Planned removal date.
Known compatibility considerations.
Use standardized deprecation and sunset headers where appropriate.
Do not remove APIs used by production consumers without an approved migration process.
46. API Development Workflow
Before implementing an endpoint:
Read AGENTS.md.
Read ARCHITECTURE.md.
Read dev-guide.md.
Read SECURITY.md.
Read DATABASE_DESIGN.md.
Review existing endpoints and shared components.
Define the business use case.
Define the required permission.
Define tenant and organization scope.
Define the API contract.
During implementation:
Create request and response DTOs.
Implement validation.
Implement application services.
Enforce authorization.
Implement tenant-aware persistence.
Implement the controller.
Add audit records where required.
Add automated tests.
Update OpenAPI documentation.
Update generated clients where required.
Before merging:
Run automated tests.
Verify module boundaries.
Verify tenant isolation.
Verify authorization.
Review API compatibility.
Review performance implications.
Review sensitive-data exposure.
Complete code review.
47. API Definition of Done
An API is complete only when:
Endpoint naming follows project standards.
HTTP methods are appropriate.
HTTP status codes are correct.
Request and response DTOs are defined.
Request validation is implemented.
Authentication is enforced.
Backend authorization is enforced.
Tenant ownership is verified.
Organization scope is verified.
Business rules are implemented.
Error responses follow RFC 9457.
Pagination is implemented where required.
Filtering and sorting are validated.
Idempotency is implemented where required.
Concurrency is handled where required.
Audit records are generated where required.
OpenAPI documentation is updated.
Automated tests pass.
No sensitive information is exposed.
Existing API consumers remain compatible.
48. API Architecture Decisions
The following decisions require formal ADRs or confirmed implementation specifications.
Decision
Proposed direction
REST versioning
URI-based major versions
Error format
RFC 9457 Problem Details
Tenant selection
Validated tenant context header
Web authentication
OIDC with secure server-side session
Mobile authentication
Authorization Code with PKCE
Standard pagination
Offset pagination
High-volume pagination
Cursor pagination
Financial representation
Decimal strings
API documentation
OpenAPI
Frontend API integration
Shared generated API client
Internal events
Spring Modulith
Distributed events
Kafka when justified
IoT protocol
Confirm against existing hardware
Real-time communication
SSE first, WebSocket when required
External payments
Provider-specific adapters

49. Final Mandatory API Rules
Never expose JPA entities directly through APIs.
Never trust client-provided tenant ownership.
Never bypass backend authorization.
Never hardcode organizational hierarchy levels.
Never expose unrestricted resource updates that bypass business workflows.
Never use floating-point arithmetic for financial calculations.
Never create duplicate financial transactions through retries.
Never return unbounded high-volume datasets.
Never expose credentials or sensitive internal errors.
Never accept unverified device telemetry or payment callbacks.
Never create undocumented production endpoints.
Never duplicate shared API infrastructure unnecessarily.
Never introduce breaking API changes without review.
Never allow platform administration to bypass tenant security implicitly.
Never mark an API complete without automated verification.

This document establishes the API contract and implementation standards for AquaSense. Every module, frontend application, mobile application, device integration, and external integration must follow these standards.
































































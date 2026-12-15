# AquaSense — Software Requirements Specification

**Version:** 1.0 (draft for stakeholder approval)  
**Date:** 15 December 2026  
**Product:** National Smart Water Management ERP  
**Deployment:** Centralized multi-tenant SaaS

## 1. Introduction

### 1.1 Purpose and audience
This specification defines the required behavior of AquaSense for utility operators, product owners, developers, hardware engineers, security reviewers, QA teams and national reporting authorities. It is a baseline for procurement, implementation, verification and acceptance, not evidence of an implemented or certified system.

### 1.2 Scope
AquaSense connects existing physical smart water meters to utility business operations, from customer registration and service connection through measurement, consumption, billing, collection and maintenance. It provides configurable utility structures, secure tenant separation and authorized national reporting. Full product scope includes distribution, NRW, GIS, inventory, support and mobile field operations.

### 1.3 References and precedence
Project planning documents: AGENTS.md, dev-guide.md, ARCHITECTURE.md, SECURITY.md, DATABASE_DESIGN.md, API_STANDARDS.md and IMPLEMENTATION_ROADMAP.md. This SRS defines required outcomes; those documents define implementation constraints. Resolve conflicts through approved change control before coding. Structure follows common SRS practices; formal standards compliance is not claimed.

### 1.4 Requirement conventions
“Shall” denotes a proposed mandatory requirement once approved. M = MVP; F = subsequent full-product release; C = conditional on approved policy or hardware capability. All requirements are draft; priority is proposed, not stakeholder-approved. Each numbered requirement includes a verification criterion. No capability is considered delivered until tested.

## 2. Product context

### 2.1 Stakeholders and actors
| Actor | Responsibilities and access boundary |
|---|---|
| Platform operator | Tenant onboarding, service health, configuration; no implicit tenant business access |
| Utility administrator | Tenant settings, organizational structure and delegated access |
| Utility manager | Authorized organizational dashboards and approvals |
| Customer service officer | Customer and connection records, support |
| Meter operator | Device registry, reading exceptions, installation history |
| Technician | Assigned work orders, field evidence, offline capture |
| Billing officer | Tariffs, billing runs, invoice exceptions |
| Finance officer | Collections, allocation, reconciliation and approved reversals |
| Storekeeper | Inventory receipts, issues, transfers and counts |
| Distribution engineer | Network assets, zones, flow and NRW analysis |
| Customer | Own authorized accounts, consumption, invoices and requests |
| National authority | Explicitly authorized aggregate reports across participating utilities |
| Auditor | Read-only access to approved records and audit evidence |
| Device / integration client | Restricted machine identity and contract-specific operations |

Actor names describe responsibilities, not hardcoded roles. One person may hold several scoped assignments subject to separation of duties.

### 2.2 System boundary
Users access web and mobile applications; meters communicate through an authenticated ingestion boundary. AquaSense validates readings and produces operational and financial records. Identity provider, payment gateways, messaging providers, maps and external authorities are separate trust boundaries. Physical meter manufacture, telecommunications coverage, hydraulic simulation, full general-ledger accounting and automatic valve control are not assumed included in the MVP.

### 2.3 Operating assumptions
Existing meter hardware is available but its protocol, accuracy, units, clock behavior and command capabilities remain unverified. Utility-specific tariffs, legal retention, tax, currency, data residency and operating calendars require approval. Tenant is the security boundary; organization is the configurable management boundary. National reporting is explicitly authorized, not a universal administrator privilege.

### 2.4 Logical workflow
Tenant onboarding → organization configuration → scoped user assignment → customer/account/connection → meter installation → authenticated telemetry → validated readings → consumption → tariff calculation → invoice → verified payment → reconciliation. Operational exceptions feed alerts, support and maintenance. Reports use authorized source records.

## 3. Functional requirements

### 3.1 Tenant and platform management

**FR-TEN-001 [M]** — The system shall create a tenant with unique code, status, timezone and currency; initialize approved settings.  
*Acceptance:* Duplicate code rejected; tenant configuration persists independently.

**FR-TEN-002 [M]** — The system shall suspend or reactivate a tenant under an authorized workflow; define permitted recovery and billing operations during suspension.  
*Acceptance:* Suspended tenant cannot perform prohibited operations; audit records transition.

**FR-TEN-003 [M]** — The system shall resolve tenant context from authenticated membership and explicit selection; deny missing or invalid context.  
*Acceptance:* Changing tenant identifier cannot expose another tenant's records.

**FR-TEN-004 [F]** — The system shall provide tenant onboarding, export and offboarding with approved retention and deletion controls.  
*Acceptance:* Export contains only authorized tenant data; deletion respects holds.

**FR-TEN-005 [F]** — The system shall enforce configurable tenant workload quotas and monitor usage.  
*Acceptance:* A tenant exceeding its quota receives a controlled rejection without blocking others.


### 3.2 Organization and service areas

**FR-ORG-001 [M]** — The system shall configure organization level types and allowed parent-child relationships without code changes.  
*Acceptance:* Two tenants can use different hierarchy depths and names.

**FR-ORG-002 [M]** — The system shall create, search, update and deactivate organizational units with unique scoped codes.  
*Acceptance:* Invalid parent and cross-tenant parent are rejected.

**FR-ORG-003 [M]** — The system shall retrieve ancestors, children and descendants for authorized units.  
*Acceptance:* Results match the configured tree and caller scope.

**FR-ORG-004 [M]** — The system shall move organizational units atomically, preventing cycles and recalculating affected access.  
*Acceptance:* Cycle rejected; old scope cannot retain unauthorized access after move.

**FR-ORG-005 [F]** — The system shall maintain effective-dated organization and service-area assignments for historical reporting.  
*Acceptance:* Historical report reproduces approved prior assignment.


### 3.3 Identity and authorization

**FR-IAM-001 [M]** — The system shall authenticate users through OIDC and enforce active user and membership status.  
*Acceptance:* Invalid, expired and disabled-user access is denied.

**FR-IAM-002 [M]** — The system shall manage application profiles linked to identity-provider subjects without storing user passwords.  
*Acceptance:* Profile maps uniquely to issuer and subject.

**FR-IAM-003 [M]** — The system shall create configurable roles from implemented permission definitions.  
*Acceptance:* New role can be configured without code changes; invented permission grants no capability.

**FR-IAM-004 [M]** — The system shall assign roles with tenant, unit, subtree, assigned-resource or self scope and optional validity period.  
*Acceptance:* Sibling unit access denied for subtree-only assignment.

**FR-IAM-005 [M]** — The system shall enforce resource-level RBAC and ABAC for reads, writes, exports and jobs.  
*Acceptance:* Direct API calls cannot bypass hidden UI controls.

**FR-IAM-006 [M]** — The system shall prevent privilege escalation and delegation beyond the administrator's authorized scope.  
*Acceptance:* Administrator cannot grant a permission or scope they cannot delegate.

**FR-IAM-007 [M]** — The system shall revoke memberships and roles and invalidate authorization caches within an approved interval.  
*Acceptance:* Revoked user loses access within the agreed interval.

**FR-IAM-008 [M]** — The system shall require MFA for privileged production accounts and support session revocation.  
*Acceptance:* Privileged login without required MFA fails.

**FR-IAM-009 [F]** — The system shall enforce maker-checker approval for configured sensitive operations.  
*Acceptance:* Initiator cannot approve their own restricted transaction.


### 3.4 Customer and service management

**FR-CUS-001 [M]** — The system shall register and update customers with tenant-unique customer numbers and validated contact details.  
*Acceptance:* Duplicate number rejected; authorized user can retrieve profile.

**FR-CUS-002 [M]** — The system shall manage customer accounts separately from customer identity.  
*Acceptance:* Multiple accounts can be represented without duplicating identity.

**FR-CUS-003 [M]** — The system shall register service connections with account, responsible unit, location and lifecycle status.  
*Acceptance:* Cross-tenant or inconsistent account linkage rejected.

**FR-CUS-004 [M]** — The system shall search and filter customers and connections by authorized scope, status and identifiers.  
*Acceptance:* Search never returns unauthorized rows or counts.

**FR-CUS-005 [F]** — The system shall manage service activation, suspension, reconnection and closure through approved workflows.  
*Acceptance:* Invalid state transition rejected; history retained.

**FR-CUS-006 [F]** — The system shall support customer ownership or account changes with effective dates and historical responsibility.  
*Acceptance:* Prior invoices remain associated with original liable account.

**FR-CUS-007 [F]** — The system shall import customer and connection records with validation, duplicate checks and error reports.  
*Acceptance:* Invalid rows reported; retry does not duplicate accepted rows.


### 3.5 Device management

**FR-DEV-001 [M]** — The system shall register physical meters with unique protocol identity, model, serial number and supported capabilities.  
*Acceptance:* Duplicate device identity rejected.

**FR-DEV-002 [M]** — The system shall provision and revoke per-device credentials securely.  
*Acceptance:* Revoked credential cannot authenticate.

**FR-DEV-003 [M]** — The system shall install a device on a service connection with effective dates and installation evidence.  
*Acceptance:* Overlapping prohibited installations rejected.

**FR-DEV-004 [M]** — The system shall replace or remove meters without overwriting historical installations or readings.  
*Acceptance:* Old and new meter history remains linked to connection.

**FR-DEV-005 [M]** — The system shall display last communication, lifecycle and health fields supported by hardware.  
*Acceptance:* Unsupported battery or health values display unknown, not fabricated values.

**FR-DEV-006 [F]** — The system shall maintain firmware and device configuration history.  
*Acceptance:* Authorized changes are versioned and auditable.

**FR-DEV-007 [C]** — The system shall issue supported remote commands only after capability, authorization and safety approval checks.  
*Acceptance:* Unsupported or expired commands rejected; delivery is not reported as execution.


### 3.6 Telemetry ingestion

**FR-IOT-001 [M]** — The system shall authenticate device messages and derive tenant from registry, not payload claims.  
*Acceptance:* Spoofed tenant or device identity cannot create accepted reading.

**FR-IOT-002 [M]** — The system shall validate message schema, units, timestamps and measurement range against approved protocol.  
*Acceptance:* Malformed messages quarantined with reason.

**FR-IOT-003 [M]** — The system shall preserve measurement and reception timestamps and raw-message provenance.  
*Acceptance:* Accepted reading traces to source message.

**FR-IOT-004 [M]** — The system shall deduplicate messages using protocol-appropriate identity across retries and partitions.  
*Acceptance:* Repeated message produces one accepted reading.

**FR-IOT-005 [M]** — The system shall handle delayed, out-of-order and offline uploads without corrupting consumption.  
*Acceptance:* Late test messages preserve correct ordering and trigger approved recalculation policy.

**FR-IOT-006 [M]** — The system shall persist accepted messages durably and expose ingestion failures and lag.  
*Acceptance:* Worker restart does not lose acknowledged durable messages.

**FR-IOT-007 [F]** — The system shall support controlled replay of quarantined or failed messages after correction.  
*Acceptance:* Replay remains idempotent and auditable.

**FR-IOT-008 [F]** — The system shall detect missing communication using configurable device-specific thresholds.  
*Acceptance:* Offline alert occurs after configured interval; recovery recorded.


### 3.7 Meter readings and consumption

**FR-MET-001 [M]** — The system shall distinguish raw, pending, validated, rejected and corrected readings.  
*Acceptance:* Only eligible validated readings feed billing.

**FR-MET-002 [M]** — The system shall normalize supported units and calculate usage using approved cumulative or interval rules.  
*Acceptance:* Known test vectors produce exact expected consumption.

**FR-MET-003 [M]** — The system shall handle meter resets, rollover, replacement and negative deltas through explicit rules or exceptions.  
*Acceptance:* Unexplained negative delta is not billed automatically.

**FR-MET-004 [M]** — The system shall provide scoped reading history and consumption summaries by time range.  
*Acceptance:* Summary reconciles with eligible source readings.

**FR-MET-005 [M]** — The system shall record correction reason, actor, original value and calculation version.  
*Acceptance:* Original reading remains traceable after correction.

**FR-MET-006 [F]** — The system shall support manual readings with evidence, validation and approval where required.  
*Acceptance:* Manual reading provenance is distinguishable from device telemetry.

**FR-MET-007 [F]** — The system shall detect potential leaks and unusual usage using approved configurable thresholds.  
*Acceptance:* Synthetic threshold breach creates alert; alert is not represented as confirmed leak.


### 3.8 Water distribution

**FR-DST-001 [F]** — The system shall maintain network zones, supply points, reservoirs, pipes and bulk-meter associations where data exists.  
*Acceptance:* Authorized operator can locate and relate network assets.

**FR-DST-002 [F]** — The system shall record supply schedules, outages and restoration events with affected service areas.  
*Acceptance:* Outage history and affected area are retrievable.

**FR-DST-003 [F]** — The system shall compare measured inflow and outflow for defined network boundaries and periods.  
*Acceptance:* Report identifies measurement coverage and missing data.

**FR-DST-004 [C]** — The system shall display pressure, flow or reservoir levels only when supported by verified sensors.  
*Acceptance:* Unavailable signals are marked unavailable.


### 3.9 Non-revenue water

**FR-NRW-001 [F]** — The system shall calculate NRW volume as system input volume minus billed authorized consumption for a consistent boundary and period.  
*Acceptance:* Input 1000 m3 and billed 750 m3 yields 250 m3 NRW.

**FR-NRW-002 [F]** — The system shall calculate NRW percentage only when valid positive input volume exists.  
*Acceptance:* Example yields 25%; zero denominator yields unavailable.

**FR-NRW-003 [F]** — The system shall separate unbilled authorized consumption, apparent losses and real losses where evidence permits.  
*Acceptance:* Unknown components are not silently treated as zero.

**FR-NRW-004 [F]** — The system shall track water-balance data quality, estimates and revisions.  
*Acceptance:* Report shows coverage, assumptions and revision history.

**FR-NRW-005 [F]** — The system shall compare NRW by authorized zone and time period and create investigation tasks.  
*Acceptance:* User can drill into authorized evidence and assign follow-up.


### 3.10 Tariffs and billing

**FR-BIL-001 [M]** — The system shall configure versioned tariffs with effective dates, customer class and approved calculation rules.  
*Acceptance:* Historical invoice retains original tariff version.

**FR-BIL-002 [M]** — The system shall manage billing periods with explicit timezone and close controls.  
*Acceptance:* Closed period cannot be changed by ordinary billing run.

**FR-BIL-003 [M]** — The system shall calculate charges from validated consumption using decimal arithmetic and approved rounding.  
*Acceptance:* Approved tariff test vectors match exact expected totals.

**FR-BIL-004 [M]** — The system shall generate invoices with unique numbers, line items and source references.  
*Acceptance:* Retry or concurrent run does not create duplicate regular invoice.

**FR-BIL-005 [M]** — The system shall provide billing preview and exception reporting before final issuance.  
*Acceptance:* Missing or invalid reading appears as exception rather than silent zero.

**FR-BIL-006 [M]** — The system shall preserve issued invoice amounts and historical calculation inputs.  
*Acceptance:* Later tariff change does not alter issued invoice.

**FR-BIL-007 [F]** — The system shall support approved credits, debits, cancellation and rebilling with linked records.  
*Acceptance:* Adjustment is auditable and original invoice retained.

**FR-BIL-008 [F]** — The system shall support asynchronous bulk billing with progress and per-account results.  
*Acceptance:* Interrupted run resumes or retries without duplicate invoices.

**FR-BIL-009 [C]** — The system shall apply taxes, subsidies, penalties and estimated billing only under approved policy.  
*Acceptance:* Configured rule matches approved examples and displays reason.


### 3.11 Payments and finance

**FR-PAY-001 [F]** — The system shall record payment initiation and verified provider or authorized manual payment references.  
*Acceptance:* Unverified callback does not mark invoice paid.

**FR-PAY-002 [F]** — The system shall authenticate callbacks and deduplicate provider transaction references.  
*Acceptance:* Repeated callback produces one financial effect.

**FR-PAY-003 [F]** — The system shall allocate verified payments to eligible invoices and maintain unapplied balances.  
*Acceptance:* Allocations cannot exceed available amount under concurrent requests.

**FR-PAY-004 [F]** — The system shall reconcile provider statements against internal transactions and record discrepancies.  
*Acceptance:* Unmatched entries remain visible until resolved.

**FR-PAY-005 [F]** — The system shall process approved refunds and reversals through linked immutable records.  
*Acceptance:* Original payment remains visible; balance reflects reversal.

**FR-PAY-006 [F]** — The system shall maintain auditable receivables and collection ledger with transaction references.  
*Acceptance:* Ledger totals reconcile to invoices, credits and allocations.

**FR-PAY-007 [F]** — The system shall produce aging, collection and outstanding-balance reports by authorized scope.  
*Acceptance:* Report totals reconcile with ledger at selected cutoff.


### 3.12 Inventory

**FR-INV-001 [F]** — The system shall manage item catalog, units, serial tracking and stock locations.  
*Acceptance:* Duplicate scoped item code rejected.

**FR-INV-002 [F]** — The system shall record receipts, issues, transfers and adjustments with source references.  
*Acceptance:* Transfer creates balanced source and destination movements atomically.

**FR-INV-003 [F]** — The system shall maintain stock balances consistent with movement history.  
*Acceptance:* Concurrent issues cannot violate approved negative-stock policy.

**FR-INV-004 [F]** — The system shall link serialized meter stock to device registration and installation.  
*Acceptance:* Issued serial can be traced to device and work order.

**FR-INV-005 [F]** — The system shall support stock counts, variance approval and low-stock alerts.  
*Acceptance:* Approved variance produces movement and audit record.


### 3.13 Maintenance and technician management

**FR-MNT-001 [F]** — The system shall create maintenance requests and work orders linked to device, connection or asset.  
*Acceptance:* Request can be traced to affected asset.

**FR-MNT-002 [F]** — The system shall assign technicians based on authorized scope and availability information.  
*Acceptance:* Unauthorized technician assignment rejected.

**FR-MNT-003 [F]** — The system shall track scheduled, assigned, in-progress, completed and cancelled work with history.  
*Acceptance:* Invalid transition rejected; completion evidence retained.

**FR-MNT-004 [F]** — The system shall capture inspections, photos, parts used and installation or replacement details.  
*Acceptance:* Work order links to inventory and device history.

**FR-MNT-005 [F]** — The system shall provide preventive maintenance schedules and overdue reports.  
*Acceptance:* Due task appears once according to approved schedule.


### 3.14 Support tickets

**FR-SUP-001 [F]** — The system shall allow customers and staff to submit categorized support tickets.  
*Acceptance:* Customer sees only their own authorized tickets.

**FR-SUP-002 [F]** — The system shall assign, prioritize, escalate and resolve tickets with status history.  
*Acceptance:* Escalation and resolution timestamps retained.

**FR-SUP-003 [F]** — The system shall link tickets to invoices, devices or work orders without exposing unauthorized records.  
*Acceptance:* Linked record access independently checked.

**FR-SUP-004 [F]** — The system shall track response and resolution against configurable service targets.  
*Acceptance:* Overdue ticket appears in authorized queue.


### 3.15 GIS and mapping

**FR-GIS-001 [F]** — The system shall store and validate geographic points, lines and service-area polygons.  
*Acceptance:* Invalid coordinates or geometry rejected.

**FR-GIS-002 [F]** — The system shall display authorized customers, meters, assets and work orders on maps.  
*Acceptance:* Map and cluster counts exclude unauthorized resources.

**FR-GIS-003 [F]** — The system shall support bounding-box queries, clustering and organization filters.  
*Acceptance:* Large map queries remain bounded and paginated or clustered.

**FR-GIS-004 [F]** — The system shall record location source, accuracy and update history where available.  
*Acceptance:* Unknown accuracy is not presented as verified precision.


### 3.16 Alerts and notifications

**FR-ALT-001 [M]** — The system shall create alerts for configured telemetry or operational exceptions with severity and status.  
*Acceptance:* Repeated event follows configured deduplication policy.

**FR-ALT-002 [F]** — The system shall assign, acknowledge, escalate and resolve alerts with history.  
*Acceptance:* Acknowledgement does not falsely mark underlying fault resolved.

**FR-ALT-003 [F]** — The system shall send approved email, SMS, push or in-app notifications through adapters.  
*Acceptance:* Delivery failure recorded and retried according to policy.

**FR-ALT-004 [F]** — The system shall respect recipient authorization, preferences and required operational notices.  
*Acceptance:* Notification cannot reveal another tenant's data.


### 3.17 Dashboards and reporting

**FR-REP-001 [M]** — The system shall show scoped customer, connection, meter, consumption and billing indicators.  
*Acceptance:* Dashboard values reconcile with authorized source records.

**FR-REP-002 [F]** — The system shall provide operational, financial, inventory, maintenance and NRW reports with date and scope filters.  
*Acceptance:* Report totals match defined metric formulas and cutoff.

**FR-REP-003 [F]** — The system shall export large reports asynchronously with protected download links.  
*Acceptance:* Unauthorized user cannot retrieve export; expired link fails.

**FR-REP-004 [F]** — The system shall provide explicitly authorized national aggregates across participating tenants.  
*Acceptance:* Unauthorized tenant excluded; drill-down requires separate permission.

**FR-REP-005 [F]** — The system shall expose report freshness, units, coverage and metric definitions.  
*Acceptance:* Stale or incomplete data is visibly labeled.


### 3.18 Customer portal

**FR-POR-001 [M]** — The system shall allow customer to view own account, validated consumption and issued invoices.  
*Acceptance:* Customer cannot retrieve another customer's account by changing ID.

**FR-POR-002 [F]** — The system shall allow customers to submit service requests and view progress.  
*Acceptance:* Request status and history visible to authorized customer.

**FR-POR-003 [F]** — The system shall allow payment initiation through approved provider and display verified status.  
*Acceptance:* Client-side success alone does not update balance.


### 3.19 Mobile applications

**FR-MOB-001 [F]** — The system shall provide technician access to assigned work orders and device information.  
*Acceptance:* Unassigned work is inaccessible.

**FR-MOB-002 [F]** — The system shall capture authorized field data offline in protected local storage.  
*Acceptance:* Offline entry survives restart without exposing credentials.

**FR-MOB-003 [F]** — The system shall synchronize offline submissions with idempotency and conflict handling.  
*Acceptance:* Repeated sync creates no duplicate work or stock movement.

**FR-MOB-004 [F]** — The system shall revalidate authorization at sync and quarantine rejected changes for review.  
*Acceptance:* Revoked assignment cannot silently update server state.

**FR-MOB-005 [F]** — The system shall provide customer mobile access to approved portal features.  
*Acceptance:* Mobile access follows same ownership rules as web.


### 3.20 Audit and workflow

**FR-AUD-001 [M]** — The system shall record actor, tenant, action, resource, timestamp, result and correlation for sensitive operations.  
*Acceptance:* Audit record exists for role changes, billing and device installation.

**FR-AUD-002 [M]** — The system shall protect audit records from ordinary update and deletion and redact secrets.  
*Acceptance:* Runtime user cannot alter audit history.

**FR-AUD-003 [F]** — The system shall configure approved workflow steps and approver scopes without executable user-supplied code.  
*Acceptance:* Unauthorized approval and self-approval where prohibited fail.

**FR-AUD-004 [F]** — The system shall provide authorized audit search and export with retention controls.  
*Acceptance:* Audit export respects scope and records export event.

## 4. External interface requirements

| ID | Interface | Requirement and verification |
|---|---|---|
| IF-01 | Web | Responsive browser interface with permission-aware navigation, shared tables, forms, filters and organization selectors; verify keyboard and mobile-width workflows. |
| IF-02 | Mobile | Flutter client with secure authentication and offline technician workflows; verify interrupted synchronization. |
| IF-03 | REST | Versioned JSON API, OpenAPI, RFC 9457 errors, bounded pagination and stable identifiers; validate contracts in CI. |
| IF-04 | Identity | Keycloak OIDC; verify issuer, audience, signature and expiry and server-side business permissions. |
| IF-05 | Hardware | Protocol adapter shall implement approved firmware contract, authentication, units, message identity and acknowledgement behavior; test on real hardware. MQTT/EMQX is proposed, not confirmed. |
| IF-06 | Payment | Provider adapter shall verify callbacks, query status and reconcile statements according to signed provider specification; test sandbox and approved live pilot. |
| IF-07 | Events | Versioned event envelope with event ID, tenant, correlation and timestamp; test duplicate delivery and recovery. |
| IF-08 | GIS | GeoJSON with WGS84 longitude/latitude; verify coordinate validation and scoped bounding-box queries. |
| IF-09 | Files | Private object storage with content validation, authorized retrieval and retention; test cross-tenant access. |
| IF-10 | Messaging | Approved provider adapters with delivery status, retry and recipient controls; test failed delivery. |
| IF-11 | External authorities | Explicitly approved aggregate data contracts, authentication, purpose and scope; test unauthorized access denial. |

## 5. Data requirements and business rules

| ID | Rule |
|---|---|
| BR-01 | Tenant-owned relationships must never reference another tenant's records. Use enforceable composite relationships and tenant-scoped access. |
| BR-02 | Organizational hierarchy is configurable and acyclic. Scope follows authorized relationships, not hardcoded administrative names. |
| BR-03 | Customer, account, connection, device and installation are distinct entities. Historical assignments are preserved. |
| BR-04 | Measurement time and reception time are distinct. Resolve installation by effective measurement time, subject to clock validation. |
| BR-05 | Consumption is calculated from approved reading semantics; resets and replacements require explicit handling. No silent estimation. |
| BR-06 | Tariffs are effective-dated and immutable after use; invoice calculation preserves rule version, readings, quantities and rounding. |
| BR-07 | Regular invoice uniqueness follows approved billable account/connection and period identity. Corrections use linked adjustments. |
| BR-08 | Financial values use decimal arithmetic; currency and rounding policy are explicit. |
| BR-09 | Payment verification, allocation and reconciliation are distinct states. No over-allocation or untracked reversal. |
| BR-10 | Stock movements are the authoritative inventory history; balances must reconcile. |
| BR-11 | NRW calculations use compatible boundary, period and units; estimates and missing values are disclosed. |
| BR-12 | National aggregate access is separate from tenant administration and does not imply access to personal data. |
| BR-13 | A remote command accepted by the platform is not proof of physical execution. |
| BR-14 | Audit, financial and validated reading records are not silently overwritten or deleted. |
| BR-15 | All time ranges use explicit timezone and inclusive-start/exclusive-end semantics where applicable. |

### 5.1 Logical entities
Tenant → organization units and memberships; user → scoped role assignments → permissions; customer → accounts → service connections; device → installation → connection; device → readings → consumption records; tariff plan → versions → rules; billing period → invoice → invoice items; payment → allocations → invoices; stock location → movements; asset → maintenance request → work order; ticket → support history; alert → acknowledgement history; audit and integration events link to their owning tenant and resource.

### 5.2 Data lifecycle
Classify public reference, internal operational, confidential customer/financial and restricted credential data. Define collection purpose, owner, retention, archival and deletion for each class. Credentials must not appear in logs or exports. Retention periods are pending legal and utility approval. Financial and audit holds override ordinary deletion. Raw telemetry and validated readings have separate retention policies.

## 6. Non-functional requirements
All numeric targets below are proposed acceptance targets, not measured guarantees. Final workload and test environment require approval.

| ID | Requirement | Verification |
|---|---|---|
| NFR-01 | Standard read API p95 ≤ 300 ms and write p95 ≤ 500 ms under approved representative load, excluding external provider waits. | Load test with documented dataset and concurrency. |
| NFR-02 | Proposed monthly service availability ≥ 99.9%; define service boundary and exclusions before contract approval. | Synthetic monitoring and monthly availability calculation. |
| NFR-03 | Telemetry capacity shall meet approved peak rate including reconnect bursts. | Sustained and burst ingestion test with no unexplained accepted-message loss. |
| NFR-04 | Tenant isolation shall hold for all APIs, jobs, caches, files and events. | Negative tests with at least two tenants and distinct scopes. |
| NFR-05 | Encrypt production transport and protected storage/backups; manage keys and secrets separately. | Configuration review and transport tests. |
| NFR-06 | Enforce least privilege, privileged MFA and secure session revocation. | Identity and authorization tests. |
| NFR-07 | Shared-schema database runtime role shall not bypass RLS if that tenancy strategy is approved; use transaction-scoped context. | Connection pool and missing-context tests. |
| NFR-08 | No unresolved critical security findings at release; high findings require explicit risk disposition. | Security assessment and release gate. |
| NFR-09 | Backup and recovery shall meet approved RPO/RTO; proposed pilot targets 15 minutes and 4 hours respectively. | Timed restoration and data-loss measurement. |
| NFR-10 | Web critical workflows should meet WCAG 2.2 AA as proposed accessibility target. | Automated and manual keyboard/screen-reader review. |
| NFR-11 | Support Unicode and configurable locale, timezone and currency; English and Amharic proposed initially. | Locale and date/currency tests; translation review. |
| NFR-12 | Maintain documented module boundaries and automated architecture checks. | Spring Modulith verification and code review. |
| NFR-13 | Expose health, latency, errors, ingestion lag, billing job status and security alerts. | Inject failures and verify monitoring/alert routing. |
| NFR-14 | Bound requests, exports, map queries and tenant resource consumption. | Abuse and noisy-neighbor tests. |
| NFR-15 | Preserve consistency under concurrent billing, payment allocation and stock operations. | Parallel transaction and retry tests. |
| NFR-16 | Support repeatable deployment, versioned migrations and recovery procedures. | Staging deployment and migration rehearsal. |
| NFR-17 | Avoid sensitive data in logs, traces and public errors. | Automated secret scanning and log review. |
| NFR-18 | Support backward-compatible API evolution and documented deprecation. | Contract diff and client regression tests. |
| NFR-19 | Protect offline mobile data and revalidate authorization during sync. | Lost-session, revoked-user and conflict tests. |
| NFR-20 | Provide understandable errors, loading, empty and retry states for critical UI flows. | End-to-end usability review. |

### 6.1 Capacity planning
For illustration only, 100,000 meters reporting every 15 minutes produce 9.6 million messages/day, approximately 111 messages/second on average before retries or bursts. Actual capacity must be calculated from meter population, interval, payload size, retention, reconnect behavior and peak factor. Test concurrent billing and reporting against ingestion. No national-scale capacity is certified by this document.

## 7. Use cases and acceptance scenarios

| ID | Actor / precondition | Main flow | Exception / expected result | Trace |
|---|---|---|---|---|
| UC-01 | Platform operator, authenticated | Create tenant; configure hierarchy; invite administrator | Duplicate tenant rejected; no implicit business access | TEN, ORG, IAM |
| UC-02 | Utility officer, scoped | Register customer; create account and connection; install meter | Invalid cross-tenant link rejected; history retained | CUS, DEV |
| UC-03 | Provisioned meter | Authenticate; ingest; validate; persist; calculate usage | Duplicate ignored; invalid data quarantined; late data reviewed | IOT, MET |
| UC-04 | Billing officer, open period | Select tariff; preview; resolve exceptions; issue invoice | Missing reading flagged; retry does not duplicate invoice | BIL, MET |
| UC-05 | Customer and finance officer | Initiate payment; verify callback; allocate; reconcile | Invalid signature rejected; duplicate callback harmless | PAY, POR |
| UC-06 | Technician, assigned work | Download task; capture offline; reconnect; sync; complete | Revoked scope rejected; conflict surfaced | MNT, MOB, INV |
| UC-07 | Distribution engineer | Select zone and period; calculate water balance; investigate | Missing input yields incomplete result, not false zero | DST, NRW |
| UC-08 | National analyst | Select approved tenants; view aggregate; export | Unauthorized tenant excluded; personal drill-down denied | REP, IAM |
| UC-09 | Customer | View own invoice; submit ticket; track resolution | Other customer's resource concealed | POR, SUP |
| UC-10 | Security operator | Revoke compromised device or user; inspect audit | Subsequent access denied within approved revocation window | IAM, DEV, AUD |

## 8. Verification and release strategy

### 8.1 Traceability
Each FR, IF, BR and NFR identifier must be mapped to implementation tasks, test cases and release evidence. Functional acceptance criteria in section 3 are minimum tests, not exhaustive suites. QA must add negative, boundary, concurrency and recovery cases. Record test environment, build version, result and defect reference. Status begins NOT TESTED for all requirements.

### 8.2 Release gates
| Gate | Scope | Required evidence |
|---|---|---|
| G1 Foundation | TEN, ORG, IAM, AUD | Tenant isolation, scoped permissions, migrations and CI verified |
| G2 Meter integration | CUS, DEV, IOT, MET | Real hardware ingestion, deduplication, replacement and calculation tests |
| G3 MVP | BIL, POR, REP plus G1–G2 | End-to-end real meter to correct invoice; approved tariff vectors |
| G4 Full operations | PAY, INV, MNT, SUP, GIS, DST, NRW, ALT, MOB | Module acceptance and integration tests, verified payment sandbox |
| G5 Pilot | Applicable NFR and interfaces | Security review, restore test, load test, utility UAT and operational training |
| G6 Expansion | Approved national scope | Pilot sign-off, capacity evidence, support readiness and rollout plan |

### 8.3 Acceptance responsibility
Product owner approves business behavior; utility finance approves tariff and reconciliation vectors; hardware lead approves protocol and meter accuracy evidence; security lead approves isolation and security tests; operations lead approves recovery and capacity; authorized utility representatives sign UAT. Named owners and dates remain to be assigned.

## 9. Design constraints
Use Java 21 and compatible Spring Boot, modular monolith with Spring Modulith, separate scalable IoT ingestion, PostgreSQL/PostGIS, Flyway, Keycloak, Next.js/TypeScript and Flutter. Redis, Kafka, EMQX and Kubernetes are introduced according to approved architecture and measured requirements. Shared-schema tenancy with RLS and closure-table hierarchy are proposed baseline decisions requiring ADR confirmation. No premature microservice extraction, fixed hierarchy, hardcoded business roles or mock production success. See project architecture and API standards for implementation detail.

## 10. Open decisions and risks
| ID | Decision / risk | Owner to confirm | Blocks |
|---|---|---|---|
| TBD-01 | Tenant contractual boundary and cross-tenant memberships | Product / utility | TEN, IAM |
| TBD-02 | Hardware protocol, message identity, units, accuracy, clock, security and commands | Hardware lead | DEV, IOT, MET |
| TBD-03 | Tariff tiers, taxes, rounding, estimates, billing cycle and invoice granularity | Utility finance | BIL |
| TBD-04 | Payment providers, settlement and reconciliation contracts | Finance / integration | PAY |
| TBD-05 | National reporting authority, aggregation rules and privacy | Governance | REP |
| TBD-06 | Meter counts, transmission interval, burst and retention | Operations / hardware | NFR-03 |
| TBD-07 | Legal, regulatory, hosting and data residency requirements | Legal / governance | Production |
| TBD-08 | Availability, recovery and performance commitments | Operations / product | NFR-01–03, 09 |
| TBD-09 | Distribution data coverage, water-balance boundaries and sensor availability | Utility engineering | DST, NRW |
| TBD-10 | Customer account multiplicity and ownership transfer rules | Utility operations | CUS, BIL |
| TBD-11 | Languages, accessibility and field device support | Product / users | UI, MOB |
| TBD-12 | Remote command safety, approvals and physical fail-safe behavior | Utility / hardware | DEV conditional commands |
| TBD-13 | Migration from legacy utility records and data quality | Utility / migration team | Pilot |
| TBD-14 | Retention, deletion, audit access and incident notification rules | Legal / security | AUD, production |

## 11. Change control and approval
Changes require a documented request, affected requirement IDs, impact on security/data/interfaces, acceptance updates and approval by responsible stakeholders. Do not treat proposed requirements as confirmed operational policy. Maintain version history and link approved decisions to ADRs and backlog items.

| Approval role | Name | Decision / date |
|---|---|---|
| Product owner | Pending | Pending |
| Utility representative | Pending | Pending |
| Technical lead | Pending | Pending |
| Hardware lead | Pending | Pending |
| Finance representative | Pending | Pending |
| Security / operations lead | Pending | Pending |

## 12. Glossary
- **SaaS:** Software as a Service.
- **Tenant:** Independent data and authorization boundary.
- **RBAC / ABAC:** Role-based / attribute-based access control.
- **IoT / MQTT:** Internet of Things / messaging protocol.
- **NRW:** Non-revenue water; system input less billed authorized consumption.
- **GIS:** Geographic information system.
- **RLS:** PostgreSQL row-level security.
- **RPO / RTO:** Recovery point / recovery time objective.
- **UAT:** User acceptance testing.
- **ADR:** Architecture decision record.
- **MVP:** Minimum viable product.

**End of specification — draft for approval.**

# AquaSense Requirements Traceability Matrix

**Last updated:** 2026-12-15  
**Source of truth:** `srs.md` v1.0 (draft)  
**Generator:** `scripts/generate-rtm.mjs`

Statuses: `NOT_STARTED` | `PLANNED` | `IN_PROGRESS` | `IMPLEMENTED` | `VERIFIED` | `BLOCKED` | `DEFERRED`

External interfaces (IF-01–IF-11), business rules (BR-01–BR-15), and use cases (UC-01–UC-10) remain documented in `srs.md` sections 4–7; extend this matrix when those identifiers are mapped to modules.

| Requirement ID | Description | Priority (M/F/C) | Module tag | Implementation phase | Status | Evidence |
|---|---|---:|---|---|---|---|
| FR-TEN-001 | The system shall create a tenant with unique code, status, timezone and currency; initialize approved settings. | M | TEN | 2 | VERIFIED | `TenantManagementService`, `TenantSettingsInitializationService`; `PlatformTenantControllerTest`, `TenantSettingsControllerTest` |
| FR-TEN-002 | The system shall suspend or reactivate a tenant under an authorized workflow; define permitted recovery and billing operations during suspension. | M | TEN | 2 | IN_PROGRESS | Suspend/activate + `audit_logs` entries (`TenantLifecycleAuditIntegrationTest`); maker-checker and billing rules pending |
| FR-TEN-003 | The system shall resolve tenant context from authenticated membership and explicit selection; deny missing or invalid context. | M | TEN | 2 | IN_PROGRESS | `TenantContextFilter`; `tenant_memberships` enforced via `OrganizationTenantAccessVerifier` + `TenantMembershipAccessIntegrationTest`; dev authorities retained for local tests |
| FR-TEN-004 | The system shall provide tenant onboarding, export and offboarding with approved retention and deletion controls. | F | TEN | 2 | NOT_STARTED | — |
| FR-TEN-005 | The system shall enforce configurable tenant workload quotas and monitor usage. | F | TEN | 2 | NOT_STARTED | — |
| FR-ORG-001 | The system shall configure organization level types and allowed parent-child relationships without code changes. | M | ORG | 2 | VERIFIED | `OrganizationLevelService`, level rules; `TenantIsolationIntegrationTest` |
| FR-ORG-002 | The system shall create, search, update and deactivate organizational units with unique scoped codes. | M | ORG | 2 | VERIFIED | `OrganizationUnitService`; web create form + APIs |
| FR-ORG-003 | The system shall retrieve ancestors, children and descendants for authorized units. | M | ORG | 2 | VERIFIED | `OrganizationHierarchyIntegrationTest` |
| FR-ORG-004 | The system shall move organizational units atomically, preventing cycles and recalculating affected access. | M | ORG | 2 | VERIFIED | `OrganizationHierarchyIntegrationTest`; IAM access recalculation Phase 3 |
| FR-ORG-005 | The system shall maintain effective-dated organization and service-area assignments for historical reporting. | F | ORG | 2 | NOT_STARTED | — |
| FR-IAM-001 | The system shall authenticate users through OIDC and enforce active user and membership status. | M | IAM | 3 | IN_PROGRESS | Keycloak + `oidc` profile; `GET /api/v1/users/me/tenants`; web tenant picker; membership enforced on tenant routes |
| FR-IAM-002 | The system shall manage application profiles linked to identity-provider subjects without storing user passwords. | M | IAM | 3 | VERIFIED | `V005__identity_users_and_memberships`, `UserIdentityService`, `GET /api/v1/users/me`, platform membership grant API |
| FR-IAM-003 | The system shall create configurable roles from implemented permission definitions. | M | IAM | 3 | VERIFIED | `V006__roles_and_permissions`, permission catalog API, tenant role CRUD, `PUT /roles/{id}/permissions`; seeded catalog rejects unknown codes |
| FR-IAM-004 | The system shall assign roles with tenant, unit, subtree, assigned-resource or self scope and optional validity period. | M | IAM | 3 | IN_PROGRESS | `V007`–`V008` scopes + validity; org enforcement for unit/subtree; `SELF`/`ASSIGNED_RESOURCE` schema + validation; per-resource enforcement when modules exist |
| FR-IAM-005 | The system shall enforce resource-level RBAC and ABAC for reads, writes, exports and jobs. | M | IAM | 3 | IN_PROGRESS | Backend `@PreAuthorize` + org unit scope; web `AdminNav` + org admin page hide create actions via `/users/me/permissions` (UI only) |
| FR-IAM-006 | The system shall prevent privilege escalation and delegation beyond the administrator's authorized scope. | M | IAM | 3 | IN_PROGRESS | Role permission replacement and role assignment require acting user to hold delegated permission set; unknown catalog codes rejected |
| FR-IAM-007 | The system shall revoke memberships and roles and invalidate authorization caches within an approved interval. | M | IAM | 3 | PARTIAL | `DELETE /api/v1/platform/tenants/{id}/memberships/{userId}` + `GET/DELETE /api/v1/user-roles`; immediate DB-backed permission revocation (`MembershipAndRoleRevocationIntegrationTest`); OIDC session revocation deferred to FR-IAM-008 |
| FR-IAM-008 | The system shall require MFA for privileged production accounts and support session revocation. | M | IAM | 3 | NOT_STARTED | — |
| FR-IAM-009 | The system shall enforce maker-checker approval for configured sensitive operations. | F | IAM | 3 | IN_PROGRESS | `billingAdjustmentsRequireApproval` + `paymentRefundsRequireApproval`; approve APIs block self-approval |
| FR-CUS-001 | The system shall register and update customers with tenant-unique customer numbers and validated contact details. | M | CUS | 4 | VERIFIED | `V009`, CRUD APIs, RLS, web admin; backend integration tests |
| FR-CUS-002 | The system shall manage customer accounts separately from customer identity. | M | CUS | 4 | VERIFIED | `customer_accounts`, default + additional accounts APIs; web customer accounts page |
| FR-CUS-003 | The system shall register service connections with account, responsible unit, location and lifecycle status. | M | CUS | 4 | VERIFIED | Full CRUD lifecycle + web; `service_address` text; PostGIS deferred |
| FR-CUS-004 | The system shall search and filter customers and connections by authorized scope, status and identifiers. | M | CUS | 4 | VERIFIED | Customer search/filter; connection filters; customer detail lists connections by customer |
| FR-CUS-005 | The system shall manage service activation, suspension, reconnection and closure through approved workflows. | F | CUS | 4 | IN_PROGRESS | Status transition rules + history (`V011`); PATCH + history API; suspend/reconnect in web (no multi-step approval yet) |
| FR-CUS-006 | The system shall support customer ownership or account changes with effective dates and historical responsibility. | F | CUS | 4 | NOT_STARTED | — |
| FR-CUS-007 | The system shall import customer and connection records with validation, duplicate checks and error reports. | F | CUS | 4 | NOT_STARTED | — |
| FR-DEV-001 | The system shall register physical meters with unique protocol identity, model, serial number and supported capabilities. | M | DEV | 5 | IN_PROGRESS | `V012`, `device_models` + `devices`, register/list APIs, seed model capabilities; web devices admin |
| FR-DEV-002 | The system shall provision and revoke per-device credentials securely. | M | DEV | 5 | IN_PROGRESS | Provision + list + revoke APIs; `DeviceSecretStore` stub (KI-08); no plaintext secrets in DB/API |
| FR-DEV-003 | The system shall install a device on a service connection with effective dates and installation evidence. | M | DEV | 5 | VERIFIED | `V013` `device_installations`, install/removal APIs, org scope, `DeviceInstallationIntegrationTest` |
| FR-DEV-004 | The system shall replace or remove meters without overwriting historical installations or readings. | M | DEV | 5 | VERIFIED | Historical installation rows; device detail history UI; re-install after removal |
| FR-DEV-005 | The system shall display last communication, lifecycle and health fields supported by hardware. | M | DEV | 5 | IN_PROGRESS | `last_seen_at` updated on accepted ingest only; device API + recent readings on device detail UI |
| FR-DEV-006 | The system shall maintain firmware and device configuration history. | F | DEV | 5 | NOT_STARTED | — |
| FR-DEV-007 | The system shall issue supported remote commands only after capability, authorization and safety approval checks. | C | DEV | 5 | NOT_STARTED | — |
| FR-IOT-001 | The system shall authenticate device messages and derive tenant from registry, not payload claims. | M | IOT | 6 | IN_PROGRESS | Ingest resolves device by `externalDeviceId` within `X-Tenant-ID` context (no tenant claim in payload) |
| FR-IOT-002 | The system shall validate message schema, units, timestamps and measurement range against approved protocol. | M | IOT | 6 | IN_PROGRESS | Validator + `V016` audit; negative and non-monotonic `sequenceNumber` rejected; schema versioning / rollover deferred |
| FR-IOT-003 | The system shall preserve measurement and reception timestamps and raw-message provenance. | M | IOT | 6 | IN_PROGRESS | `measured_at` / `received_at`; `V017` channel + optional `raw_payload` + SHA-256; simulator stores canonical JSON |
| FR-IOT-004 | The system shall deduplicate messages using protocol-appropriate identity across retries and partitions. | M | IOT | 6 | IN_PROGRESS | Unique `(tenant_id, device_id, message_id)`; duplicate ingest returns HTTP 200 in `TelemetryIngestionIntegrationTest` |
| FR-IOT-005 | The system shall handle delayed, out-of-order and offline uploads without corrupting consumption. | M | IOT | 6 | IN_PROGRESS | Out-of-order `measuredAt` accepted (distinct `message_id`); consumption phase deferred |
| FR-IOT-006 | The system shall persist accepted messages durably and expose ingestion failures and lag. | M | IOT | 6 | IN_PROGRESS | Failures list + `GET /api/v1/telemetry/ingestion-summary` (lag, counts); platform metrics/TBD |
| FR-IOT-007 | The system shall support controlled replay of quarantined or failed messages after correction. | F | IOT | 6 | NOT_STARTED | — |
| FR-IOT-008 | The system shall detect missing communication using configurable device-specific thresholds. | F | IOT | 6 | IN_PROGRESS | Tenant setting `deviceOfflineThresholdHours` + ingestion summary status; per-device model thresholds deferred |
| FR-MET-001 | The system shall distinguish raw, pending, validated, rejected and corrected readings. | M | MET | 7 | NOT_STARTED | — |
| FR-MET-002 | The system shall normalize supported units and calculate usage using approved cumulative or interval rules. | M | MET | 7 | IN_PROGRESS | Interval/total APIs; totals by `billingPeriodId`; meter reset/rollover deferred (OQ-01) |
| FR-MET-003 | The system shall handle meter resets, rollover, replacement and negative deltas through explicit rules or exceptions. | M | MET | 7 | IN_PROGRESS | Interval `classification` + exclude `NEGATIVE_DELTA` from billable totals; reset/rollover policies pending OQ-01 |
| FR-MET-004 | The system shall provide scoped reading history and consumption summaries by time range. | M | MET | 7 | IN_PROGRESS | Device/connection scope + `billingPeriodId` or instant range; `TelemetryConnectionScopeIntegrationTest`, `TelemetryBillingPeriodConsumptionIntegrationTest` |
| FR-MET-005 | The system shall record correction reason, actor, original value and calculation version. | M | MET | 7 | NOT_STARTED | — |
| FR-MET-006 | The system shall support manual readings with evidence, validation and approval where required. | F | MET | 7 | NOT_STARTED | — |
| FR-MET-007 | The system shall detect potential leaks and unusual usage using approved configurable thresholds. | F | MET | 7 | NOT_STARTED | — |
| FR-DST-001 | The system shall maintain network zones, supply points, reservoirs, pipes and bulk-meter associations where data exists. | F | DST | 11 | NOT_STARTED | — |
| FR-DST-002 | The system shall record supply schedules, outages and restoration events with affected service areas. | F | DST | 11 | NOT_STARTED | — |
| FR-DST-003 | The system shall compare measured inflow and outflow for defined network boundaries and periods. | F | DST | 11 | NOT_STARTED | — |
| FR-DST-004 | The system shall display pressure, flow or reservoir levels only when supported by verified sensors. | C | DST | 11 | NOT_STARTED | — |
| FR-NRW-001 | The system shall calculate NRW volume as system input volume minus billed authorized consumption for a consistent boundary and period. | F | NRW | 11 | NOT_STARTED | — |
| FR-NRW-002 | The system shall calculate NRW percentage only when valid positive input volume exists. | F | NRW | 11 | NOT_STARTED | — |
| FR-NRW-003 | The system shall separate unbilled authorized consumption, apparent losses and real losses where evidence permits. | F | NRW | 11 | NOT_STARTED | — |
| FR-NRW-004 | The system shall track water-balance data quality, estimates and revisions. | F | NRW | 11 | NOT_STARTED | — |
| FR-NRW-005 | The system shall compare NRW by authorized zone and time period and create investigation tasks. | F | NRW | 11 | NOT_STARTED | — |
| FR-BIL-001 | The system shall configure versioned tariffs with effective dates, customer class and approved calculation rules. | M | BIL | 8 | IN_PROGRESS | Linear + tiered preview and invoice issuance (`V028`); integration tests; customer class / version workflow deferred |
| FR-BIL-002 | The system shall manage billing periods with explicit timezone and close controls. | M | BIL | 8 | IN_PROGRESS | `V018`; list/create/get/close APIs; consumption by period; approval/maker-checker deferred |
| FR-BIL-003 | The system shall calculate charges from validated consumption using decimal arithmetic and approved rounding. | M | BIL | 8 | IN_PROGRESS | Charge preview + issuance; linear rule; tenant VAT on subtotal; tiered rules deferred |
| FR-BIL-004 | The system shall generate invoices with unique numbers, line items and source references. | M | BIL | 8 | IN_PROGRESS | Issue/bulk/cancel/rebill; invoice list exposes `balanceDue` with adjustments and payments |
| FR-BIL-005 | The system shall provide billing preview and exception reporting before final issuance. | M | BIL | 8 | IN_PROGRESS | Charge preview + `GET /api/v1/billing/issuance-exceptions`; web billing hub; batch scan / rich analytics deferred |
| FR-BIL-006 | The system shall preserve issued invoice amounts and historical calculation inputs. | M | BIL | 8 | IN_PROGRESS | Invoice header snapshots consumption, tariff, measurement window, unit prices at issuance |
| FR-BIL-007 | The system shall support approved credits, debits, cancellation and rebilling with linked records. | F | BIL | 8 | IN_PROGRESS | Cancel + rebill; adjustments `PENDING` → approve or reject (`V029`/`V030`); `balanceDue` uses applied adjustments only |
| FR-BIL-008 | The system shall support asynchronous bulk billing with progress and per-account results. | F | BIL | 8 | IN_PROGRESS | `V024` jobs + results; `asyncJob` background execution + poll; paginated `bulk-issue` retained; dedicated worker/deferred scheduling deferred |
| FR-BIL-009 | The system shall apply taxes, subsidies, penalties and estimated billing only under approved policy. | C | BIL | 8 | IN_PROGRESS | Tenant `billingVatRatePercent` + invoice VAT snapshot (`V026`); subsidies/penalties/estimated billing deferred (OQ-04) |
| FR-PAY-001 | The system shall record payment initiation and verified provider or authorized manual payment references. | F | PAY | 9 | IN_PROGRESS | `V027`; `POST /api/v1/payments/manual` (MANUAL/VERIFIED); provider integration deferred (OQ-07) |
| FR-PAY-002 | The system shall authenticate callbacks and deduplicate provider transaction references. | F | PAY | 9 | IN_PROGRESS | Tenant HMAC sandbox callback (`V030`); production gateways blocked on OQ-07 |
| FR-PAY-003 | The system shall allocate verified payments to eligible invoices and maintain unapplied balances. | F | PAY | 9 | IN_PROGRESS | Manual + deferred allocations; list/detail with unapplied; web payment detail UI; customer-scoped invoice list for allocation |
| FR-PAY-004 | The system shall reconcile provider statements against internal transactions and record discrepancies. | F | PAY | 9 | IN_PROGRESS | `V034` statement batches/lines; import + match; `UNMATCHED_STATEMENT_LINE`/`AMOUNT_MISMATCH`; `POST .../payments/{id}/reconcile`; web import UI |
| FR-PAY-005 | The system shall process approved refunds and reversals through linked immutable records. | F | PAY | 9 | IN_PROGRESS | `V031`/`V033`; refunds + allocation reversals; tenant `paymentRefundsRequireApproval` + approve/reject; web allocation-reversal form |
| FR-PAY-006 | The system shall maintain auditable receivables and collection ledger with transaction references. | F | PAY | 9 | IN_PROGRESS | `V032` append-only ledger; list + reconciliation vs aging + CSV export (5k rows) |
| FR-PAY-007 | The system shall produce aging, collection and outstanding-balance reports by authorized scope. | F | PAY | 9 | IN_PROGRESS | Tenant-wide + org-scoped aging/collections; org child breakdown API + Payments admin UI |
| FR-INV-001 | The system shall manage item catalog, units, serial tracking and stock locations. | F | INV | 10 | IN_PROGRESS | `V035` item catalog + stock locations APIs; serial flag on items; movements/balances deferred (FR-INV-002/003) |
| FR-INV-002 | The system shall record receipts, issues, transfers and adjustments with source references. | F | INV | 10 | IN_PROGRESS | Movement APIs; web receipt/issue/transfer/adjustment forms |
| FR-INV-003 | The system shall maintain stock balances consistent with movement history. | F | INV | 10 | IN_PROGRESS | `stock_balances` updated in same TX as movements; insufficient stock rejected; list balances API |
| FR-INV-004 | The system shall link serialized meter stock to device registration and installation. | F | INV | 10 | IN_PROGRESS | Serial receive + link API; device detail link UI; guided install workflow deferred |
| FR-INV-005 | The system shall support stock counts, variance approval and low-stock alerts. | F | INV | 10 | IN_PROGRESS | Low-stock API; `V040` stock count sessions + variance approval → adjustment movement; integration tests |
| FR-MNT-001 | The system shall create maintenance requests and work orders linked to device, connection or asset. | F | MNT | 10 | PARTIAL | APIs + web create request form (connection-linked); integration tests |
| FR-MNT-002 | The system shall assign technicians based on authorized scope and availability information. | F | MNT | 10 | PARTIAL | Scoped assignment API + assignable list (open WO counts); web assign form; integration test |
| FR-MNT-003 | The system shall track scheduled, assigned, in-progress, completed and cancelled work with history. | F | MNT | 10 | PARTIAL | Work order status transitions + `work_order_status_history`; integration test |
| FR-MNT-004 | The system shall capture inspections, photos, parts used and installation or replacement details. | F | MNT | 10 | PARTIAL | Evidence API; `file` module upload + `aquasense-file://` validation; parts inventory issue; web upload |
| FR-MNT-005 | The system shall provide preventive maintenance schedules and overdue reports. | F | MNT | 10 | IN_PROGRESS | `V041` schedules; due/overdue APIs; generate WO; `PATCH .../status` deactivate; advances on completion; integration tests |
| FR-SUP-001 | The system shall allow customers and staff to submit categorized support tickets. | F | SUP | 12 | PARTIAL | Staff `POST/GET /api/v1/support/tickets`; customer self-service `/api/v1/me/support/tickets` (`V046` `customer_user_links`); `CustomerSupportTicketIntegrationTest` |
| FR-SUP-002 | The system shall assign, prioritize, escalate and resolve tickets with status history. | F | SUP | 12 | PARTIAL | `V044`; assign/status/priority PATCH; status history; assignee validation; lifecycle integration test; web ticket detail |
| FR-SUP-003 | The system shall link tickets to invoices, devices or work orders without exposing unauthorized records. | F | SUP | 12 | PARTIAL | `V045` links API; cross-module validation; redacted list without target read permission; integration test |
| FR-SUP-004 | The system shall track response and resolution against configurable service targets. | F | SUP | 12 | PARTIAL | `V046` SLA due timestamps + `TenantSettingsDefaults` targets + `SupportTicketSlaIntegrationTest` |
| FR-GIS-001 | The system shall store and validate geographic points, lines and service-area polygons. | F | GIS | 11 | NOT_STARTED | — |
| FR-GIS-002 | The system shall display authorized customers, meters, assets and work orders on maps. | F | GIS | 11 | NOT_STARTED | — |
| FR-GIS-003 | The system shall support bounding-box queries, clustering and organization filters. | F | GIS | 11 | NOT_STARTED | — |
| FR-GIS-004 | The system shall record location source, accuracy and update history where available. | F | GIS | 11 | NOT_STARTED | — |
| FR-ALT-001 | The system shall create alerts for configured telemetry or operational exceptions with severity and status. | M | ALT | 7 | PARTIAL | `V049` `alerts` + `alert` module `/api/v1/alerts` with active `dedupe_key` deduplication; `AlertIntegrationTest`; web `/admin/alerts` |
| FR-ALT-002 | The system shall assign, acknowledge, escalate and resolve alerts with history. | F | ALT | 7 | VERIFIED | `V049` `alert_history` + `/api/v1/alerts/{id}/{assign,acknowledge,escalate,resolve,history}`; `AlertIntegrationTest`; web `/admin/alerts` |
| FR-ALT-003 | The system shall send approved email, SMS, push or in-app notifications through adapters. | F | ALT | 7 | NOT_STARTED | — |
| FR-ALT-004 | The system shall respect recipient authorization, preferences and required operational notices. | F | ALT | 7 | NOT_STARTED | — |
| FR-REP-001 | The system shall show scoped customer, connection, meter, consumption and billing indicators. | M | REP | 7 | VERIFIED | `V050` `report.dashboard.read`; `reporting` module `GET /api/v1/reports/indicators` (tenant + org subtree); `ReportingIndicatorsIntegrationTest`; web `/admin/reports` |
| FR-REP-002 | The system shall provide operational, financial, inventory, maintenance and NRW reports with date and scope filters. | F | REP | 7 | NOT_STARTED | — |
| FR-REP-003 | The system shall export large reports asynchronously with protected download links. | F | REP | 7 | NOT_STARTED | — |
| FR-REP-004 | The system shall provide explicitly authorized national aggregates across participating tenants. | F | REP | 7 | NOT_STARTED | — |
| FR-REP-005 | The system shall expose report freshness, units, coverage and metric definitions. | F | REP | 7 | NOT_STARTED | — |
| FR-POR-001 | The system shall allow customer to view own account, validated consumption and issued invoices. | M | POR | 8 | PARTIAL | `V047` portal permissions; `portal` module `/api/v1/me/portal/{account,consumption,invoices}`; web `/portal`; `CustomerPortalIntegrationTest` |
| FR-POR-002 | The system shall allow customers to submit service requests and view progress. | F | POR | 8 | NOT_STARTED | — |
| FR-POR-003 | The system shall allow payment initiation through approved provider and display verified status. | F | POR | 8 | NOT_STARTED | — |
| FR-MOB-001 | The system shall provide technician access to assigned work orders and device information. | F | MOB | 12 | NOT_STARTED | — |
| FR-MOB-002 | The system shall capture authorized field data offline in protected local storage. | F | MOB | 12 | NOT_STARTED | — |
| FR-MOB-003 | The system shall synchronize offline submissions with idempotency and conflict handling. | F | MOB | 12 | NOT_STARTED | — |
| FR-MOB-004 | The system shall revalidate authorization at sync and quarantine rejected changes for review. | F | MOB | 12 | NOT_STARTED | — |
| FR-MOB-005 | The system shall provide customer mobile access to approved portal features. | F | MOB | 12 | NOT_STARTED | — |
| FR-AUD-001 | The system shall record actor, tenant, action, resource, timestamp, result and correlation for sensitive operations. | M | AUD | 1 | IN_PROGRESS | `V004__audit_logs`, `AuditRecordingService`, tenant suspend/activate (`TenantLifecycleAuditIntegrationTest`) |
| FR-AUD-002 | The system shall protect audit records from ordinary update and deletion and redact secrets. | M | AUD | 1 | VERIFIED | `V051` `trg_audit_logs_immutable` trigger + `AuditSecretRedactor` + `GET /api/v1/audit-logs`; `AuditImmutabilityAndRedactionIntegrationTest` |
| FR-AUD-003 | The system shall configure approved workflow steps and approver scopes without executable user-supplied code. | F | AUD | 1 | NOT_STARTED | — |
| FR-AUD-004 | The system shall provide authorized audit search and export with retention controls. | F | AUD | 1 | NOT_STARTED | — |

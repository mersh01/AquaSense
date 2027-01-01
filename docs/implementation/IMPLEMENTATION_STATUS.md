# AquaSense Implementation Status

**Last updated:** 2026-12-19

**Repository branch:** `main` (local ahead of `origin/main`; not pushed)  
**Phase:** 8–9 in progress

## Summary

| Phase | Status |
|---|---|
| 5 — Devices | **In progress** (core registry, install, credentials) |
| 6 — Telemetry | **Started** — HTTP ingestion path (MQTT bridge deferred) |

## Completed (latest backend slice)

- **Tenant settings:** The admin form sends edited fields only. Tenant-scoped PATCH locks settings rows before merging fields; omitted values survive editing, and null quota limits remain unlimited. The sandbox payment callback secret is write-only and omitted from tenant exports. Roll out the backend first. Review earlier export access and rotate configured sandbox credentials if previously disclosed.
- **OIDC Keycloak roles (FR-IAM-001 partial):** `KeycloakJwtGrantedAuthoritiesConverter` + `OidcSecurityConfig` JWT authentication converter for `PLATFORM_OPERATOR` and realm roles.
- **Tenant access for dual-role users (FR-TEN-003 partial):** platform operators with **active tenant membership** may use tenant APIs; platform-only accounts remain blocked from `/admin` business data (`OrganizationTenantAccessVerifier`; `TenantMembershipAccessIntegrationTest`).

## Completed (this iteration)

- **Material custody:** every user, including an administrator, requests material only for themselves. Held stock can be transferred to another member; the recipient must accept before custody moves. `V093`/`V094` add transfer tables and line holder accounting. Current holders can return accepted transferred stock to store.
- **Phase 1 broken logic:** work order evidence issues parts only from the assigned technician's holdings; warehouse Issue is removed from stock operations; `CUSTOMER_WORK_ORDER` requests require an open work order in the same tenant and unit assigned to the recipient. `V095` adds the material-request work-order foreign key.
- **Phase 2 work order numbers:** `V096` adds tenant-unique `WO-YYYY-00001` numbers, backfilled in creation order. Work order APIs return number, issue type and connection address. Material requests use a searchable list of the caller's open assigned work orders and still submit the work order ID.
- **Translation Phase 1:** `V097` adds tenant languages, translations, and read-only platform packs. Lookup order is tenant translation, platform pack, then English.
- **Translation Phase 2:** Admin APIs and `/admin/translations` add or disable languages, search and edit drafts, import/export UTF-8 CSV or JSON, show completion, and publish. Unknown keys, HTML, and changed placeholders are rejected. `V098` seeds `public.signIn.welcome` with a `{name}` placeholder.
- **Translation Phase 3:** The web app uses `next-intl` with English keys for sign-in, registration, inventory, maintenance, support, alerts, and shared chrome. Users save a language on their profile. Dates and numbers follow the active locale. A catalog test fails when a referenced English key is missing. `V099` stores `preferred_language`. `V100` seeds the English UI keys.
- **Translation Phase 4:** Error responses keep `detail` and add `message`, a stable `code`, and `parameters`. OTP and staff-invite SMS, plus system consumption and leak alerts, render in the recipient language. `V101` seeds those templates and stores alert message keys.
- **Translation Phase 5:** The Flutter app uses the same keys as the web catalog, bundles English, and caches downloaded translations for offline use. Users can change language on sign-in and profile. `V102` seeds the new mobile English keys.
- **Phase 3 searchable lists:** `SearchableSelect` accepts optional server search with debounce, loading, empty and error states, and keeps a saved selection label when it is missing from the current results. Pickers that previously loaded only the first 50 or 100 customers, connections, devices, invoices, work orders, inventory items, locations, serials or service boundaries now search on the server. List APIs accept an additive `q` parameter.

## Completed (this iteration)

- **Connection detail** (`/admin/connections/[id]`): installation + status history.
- **`V015`**: `meter_readings` + `telemetry.read` / `telemetry.ingest`.
- **`V016`**: `telemetry_ingestion_failures` with RLS (rejected ingest audit).
- **Telemetry module**: ingest by registry `externalDeviceId`, dedupe by `message_id` (201 new / 200 duplicate), updates `last_seen_at` only on accept.
- **Validation (FR-IOT-002)**: units `m3|L|gal`, non-negative readings, `measuredAt` not >15m future; failures recorded in separate transaction.
- **Web**: device detail shows recent meter readings and ingestion failures (`telemetry.read`).
- **`DeviceQueryApi` / `DeviceTelemetryApi`** for modulith-safe cross-module calls.
- **`GET /api/v1/telemetry/ingestion-failures`** (tenant-scoped, optional `deviceId` filter).
- **Tests**: `TelemetryIngestionIntegrationTest`, `TelemetryValidationIntegrationTest`.
- **`GlobalExceptionHandler`**: maps `@ResponseStatus` domain exceptions to Problem Details (fixes 500 on validation errors).
- **`V017`**: `ingestion_channel`, `raw_payload`, `payload_sha256` on `meter_readings` (FR-IOT-003).
- **HTTP simulator**: `POST /api/v1/telemetry/simulator/readings` (documented in `docs/integration/IOT_PROTOCOL.md`).
- **Tests**: `TelemetryProvenanceIntegrationTest`, `TelemetryTenantIsolationIntegrationTest`.
- **`GET /api/v1/telemetry/ingestion-summary`**: per-device counts, 24h failures, latest ingest lag (FR-IOT-006).
- **Readings query**: optional `measuredFrom` / `measuredTo` filters (FR-MET-004 partial).
- **Web**: device detail “Ingestion health” panel.
- **`GET /api/v1/telemetry/consumption-intervals`**: cumulative register deltas between readings (Phase 7 start).
- **Consumption classification (FR-MET-003)**: `VALID` / `ZERO_CONSUMPTION` / `NEGATIVE_DELTA`; **`GET /api/v1/telemetry/consumption-totals`** sums billable volume only.
- **Full-period totals (FR-MET-004 / FR-POR-001 / FR-BIL-003)**: the totals service streams eligible readings across the full requested range in one transaction. The 500-reading limit remains for interval detail, not customer portal totals, charge previews or new invoices. Prior invoices have not been changed. Review historical periods with more than 500 eligible readings through the approved financial adjustment process if necessary.
- **Connection-scoped telemetry (FR-MET-004)**: optional `serviceConnectionId` on readings, ingestion summary, consumption intervals/totals, and ingestion failures; resolves active meter via `DeviceQueryApi.requireActiveDeviceForServiceConnection`.
- **Sequence validation (FR-IOT-002)**: rejects negative `sequenceNumber` on ingest.
- **Web**: connection detail shows 90-day billable consumption when an active installation exists.
- **Monotonic sequence (FR-IOT-002)**: rejects non-increasing `sequenceNumber` when provided (`NON_MONOTONIC_SEQUENCE`).
- **Billing periods (FR-BIL-002 partial)**: `V018` `billing_periods`, `POST/GET /api/v1/billing-periods`; consumption intervals/totals accept `billingPeriodId` (tenant timezone window).
- **`TenantContextFilter`**: applies tenant context to `/api/v1/billing-periods`.
- **Billing period controls**: `GET /api/v1/billing-periods` (list), `POST .../close` (idempotent 409 if already closed); `BillingPeriodTenantIsolationIntegrationTest`.
- **Communication status (FR-IOT-008 partial)**: ingestion summary exposes `communicationStatus`, `lastSeenAt`, configurable `offlineThresholdHours` (default 72h); device detail UI shows status.
- **Tenant offline threshold**: `general.deviceOfflineThresholdHours` in tenant settings; ingestion summary uses tenant default when query param omitted (`TenantSettingsQueryApi`).
- **Tariff plans (FR-BIL-001 partial)**: `V019` `tariff_plans` / `tariff_rules`; `GET/POST /api/v1/tariff-plans` with linear rule; tenant isolation tests.
- **Charge preview (FR-BIL-003 partial)**: `GET /api/v1/billing/charge-preview` (linear tariff × billable consumption + fixed charge); `TelemetryConsumptionQueryApi`; `billing.preview.read`; modulith-safe `BillingPeriodQueryApi` on `platform :: api`.
- **Invoice issuance (FR-BIL-004 partial)**: `V021` `invoices`, `invoice_items`, `billing_invoice_sequences`; `POST/GET /api/v1/billing/invoices`; per-tenant sequential numbers; duplicate period+connection guard (409); rejects closed periods (422); line items + consumption/tariff snapshot on header; `billing.invoice.read` / `billing.invoice.issue`; shared `BillingChargeCalculationService` with preview; `ServiceConnectionQueryApi` for customer linkage.
- **Issuance exceptions (FR-BIL-005 partial)**: `GET /api/v1/billing/issuance-exceptions` for open periods lists active connections missing invoices (`MISSING_INVOICE`, `NO_ACTIVE_METER`); invoice list filter `billingPeriodId`; `ServiceConnectionQueryApi.listConnections`; `DeviceQueryApi.findActiveDeviceForServiceConnection`.
- **Web billing (Phase 8 UI partial)**: `/admin/billing` period selector, issuance exceptions, invoice list, issue form; `/admin/billing/invoices/[id]` detail; nav gated by billing permissions.
- **Bulk issuance (FR-BIL-008 partial)**: `POST /api/v1/billing/invoices/bulk-issue` processes a page of `ACTIVE` connections with per-connection transactions; skips `ALREADY_INVOICED` / `NO_ACTIVE_METER`; returns issued/skipped/failed counts; web “Run bulk issue” action.
- **Invoice cancellation (FR-BIL-007 partial)**: `V022` partial unique index (one `ISSUED` per period+connection); `POST /api/v1/billing/invoices/{id}/cancel` with reason; blocks when `paid_amount` &gt; 0; enables re-issue; `billing.invoice.cancel`; web cancel form on invoice detail.
- **Rebill linkage (FR-BIL-007 partial)**: `V023` `replaces_invoice_id` on issue; optional `replacesInvoiceId` on `POST` issue; validates cancelled invoice + period/connection match; unique active rebill per cancelled invoice; web shows link to replaced invoice.
- **Bulk issuance jobs (FR-BIL-008 partial)**: `V024` durable `billing_bulk_issuance_jobs` + per-connection results; `POST/GET /api/v1/billing/bulk-issuance-jobs` (sync default, `asyncJob: true` runs in background via `@EnableAsync`); `GET .../results`; web polls until job completes.
- **Bulk job execution**: The worker receives the tenant from the server-created job before its first lookup. Programmatic transactions set PostgreSQL's transaction-local tenant. Only pending jobs can be claimed; paging is ordered by connection ID and honors `maxConnections` even on a partial page. No existing jobs are replayed.
- **Invoice adjustments (FR-BIL-007 partial)**: `V025` immutable `invoice_adjustments`; `POST/GET /api/v1/billing/invoices/{id}/adjustments` (CREDIT/DEBIT on `ISSUED` only); `balanceDue` on invoice detail; `billing.invoice.adjust`; web adjustment form + history on invoice detail.
- **Tenant VAT policy (FR-BIL-009 partial)**: `general.billingVatRatePercent` in tenant settings (0–100, default 0); `V026` snapshots `vat_rate_percent` on invoices; charge preview + issuance apply VAT on subtotal (`HALF_UP`); optional `TAX` line item; web shows VAT on invoice detail when non-zero.
- **Manual payments (FR-PAY-001 / FR-PAY-003 partial)**: `payment` module; `V027` `payment_transactions` + `payment_allocations`; `POST /api/v1/payments/manual` with reference + idempotency; allocates to invoices via `BillingInvoicePaymentApi`; updates `paid_amount`; `payment.read` / `payment.record`; web record form on invoice detail.
- **Payment list and deferred allocation (FR-PAY-003 partial)**: `GET /api/v1/payments` (optional `customerId` filter); `POST /api/v1/payments/{id}/allocations` applies unapplied balance to invoices; manual payments may omit initial allocations; admin **Payments** page; `PaymentUnappliedAllocationIntegrationTest`.
- **Tiered tariffs (FR-BIL-001 partial)**: `V028` allows `TIERED` rules; `POST /api/v1/tariff-plans` accepts `tiers[]`; increasing-block charge in preview/issuance via `TariffConsumptionChargeCalculator`; `BillingTieredTariffIntegrationTest`.
- **Payment detail and allocation UI (FR-PAY-003 partial)**: `/admin/payments/[paymentId]` with unapplied balance form; invoice picker via `GET /api/v1/billing/invoices?customerId=`; payment list shows unapplied amounts.
- **Invoice adjustment approval (FR-BIL-007 / FR-IAM-009 partial)**: `V029` adjustment `status` (`PENDING`/`APPLIED`); tenant `general.billingAdjustmentsRequireApproval`; `POST .../adjustments/{id}/approve` with maker-checker; `billing.invoice.adjust.approve`; balance due counts applied adjustments only; web approve action.
- **Invoice list balance due (FR-BIL-004 partial)**: `GET /api/v1/billing/invoices` includes `paidAmount` and `balanceDue` (batch-loaded adjustments); billing admin and payment allocation UI use balance.
- **Tiered tariff issuance (FR-BIL-001 partial)**: `BillingTieredTariffInvoiceIntegrationTest` verifies issued invoice subtotal/total for increasing-block tiers.
- **Sandbox payment callback (FR-PAY-002 interim, OQ-07)**: `V030` tenant `general.paymentSandboxCallbackSecret` (min 16 chars); `POST /api/v1/payments/callbacks/sandbox` with `X-Payment-Signature` HMAC; dedupe by `(tenant, SANDBOX, providerReference)` → 201/200; integration principal + tenant isolation via signature secret; `PaymentSandboxCallbackIntegrationTest`.
- **Adjustment reject (FR-BIL-007 partial)**: `V030` adjustment `REJECTED` + rejection audit fields; `POST .../adjustments/{id}/reject`; web reject action; `BillingInvoiceAdjustmentRejectIntegrationTest`.
- **Receivables aging (FR-PAY-007 partial)**: `BillingReceivablesQueryApi` (org scope in billing module); `GET /api/v1/payments/receivables/aging` (`payment.read`, optional `customerId` / `organizationUnitId` / `asOfDate`); buckets from issued invoice `balanceDue` vs `dueDate`; `GET .../receivables/aging/organization-breakdown`; org access via `OrganizationUnitAccessEvaluator`; admin Payments aging panel + optional org filter; `PaymentReceivablesAgingIntegrationTest`, `PaymentReceivablesOrganizationScopeIntegrationTest` + tenant header isolation.
- **Collections summary (FR-PAY-007 partial)**: `GET /api/v1/payments/collections/summary` sums verified payments by `receivedAt` (default rolling 30 days in tenant timezone); optional `customerId` and `organizationUnitId` (customer filter via service connections in org subtree); Payments page collections card.
- **Payment refunds (FR-PAY-005 partial)**: `V031` immutable `payment_refunds` + `payment_refund_allocations`; `POST /api/v1/payments/{id}/refunds` (`payment.refund`); reverses invoice `paid_amount` via `BillingInvoicePaymentApi.reversePaymentAllocation`; statuses `PARTIALLY_REFUNDED`/`REFUNDED`; net allocated/unapplied on payment reads; web unapplied refund form; `PaymentRefundIntegrationTest`.
- **Financial ledger (FR-PAY-006 partial)**: `V032` `financial_ledger_entries`; invoice issue/cancel events + payment/refund recording; `GET /api/v1/payments/ledger` + `GET /api/v1/payments/ledger/reconciliation` + `GET /api/v1/payments/ledger/export` (CSV, 5k rows); Payments page ledger/reconciliation panel + CSV download; `PaymentFinancialLedgerIntegrationTest`.
- **Refund approval (FR-PAY-005 / FR-IAM-009 partial)**: `V033` refund `status` (`PENDING`/`COMPLETED`/`REJECTED`); tenant `general.paymentRefundsRequireApproval`; `POST .../refunds/{id}/approve|reject` (`payment.refund.approve`); pending reserves balance without invoice reversal; payment detail includes `refunds[]`; web approve/reject + allocation-reversal refund form; `PaymentRefundIntegrationTest` maker-checker case.
- **Provider statement reconciliation (FR-PAY-004 partial)**: `V034` `payment_statement_batches`, `payment_statement_lines`, `payment_reconciliations`; `payment.reconcile`; `POST /api/v1/payments/reconciliation/statements`, `.../batches/{id}/match`, `GET .../batches/{id}`; `POST /api/v1/payments/{id}/reconcile`; unmatched internal payments in period; `PaymentStatementReconciliationIntegrationTest` + tenant isolation.
- **Currency discrepancies**: A statement line in a different currency from the internal payment remains unlinked with `CURRENCY_MISMATCH`. Review earlier multi-currency matches separately; no historical payment or reconciliation was changed automatically.
- **Inventory catalog and locations (FR-INV-001 partial)**: `V035` `inventory_items` + `stock_locations`; `inventory.item.*` / `inventory.location.*` permissions; `GET|POST|PATCH /api/v1/inventory/items` and `.../locations` (org-scoped location access); `TenantContextFilter` inventory routes; `InventoryItemIntegrationTest`, `InventoryStockLocationIntegrationTest`.
- **Stock movements and balances (FR-INV-002 / FR-INV-003 partial)**: `V036` `stock_movements` + `stock_balances`; receipt/issue/transfer/adjustment APIs with org manage checks; pessimistic balance updates; serial-tracked items rejected for quantity moves; `GET /api/v1/inventory/movements` + `.../balances` + `.../balances/low-stock`; `StockMovementIntegrationTest`, `StockMovementTenantIsolationIntegrationTest`.
- **Serialized meter stock (FR-INV-004 partial)**: `V037` `inventory_serial_units`; receive serial + `POST .../serials/{id}/link-device` (serial must match device); serial-specific stock movements; `DeviceQueryApi.findSerialByDeviceId`; `InventorySerialDeviceLinkIntegrationTest`; web `/admin/inventory` read-only dashboard.
- **Maintenance requests and work orders (FR-MNT-001 / FR-MNT-003 partial)**: `V038` `maintenance_requests`, `work_orders`, `work_order_status_history`; `maintenance` module; `GET|POST /api/v1/maintenance/requests`, `GET|POST /api/v1/maintenance/work-orders`, `PATCH .../status`, `GET .../status-history`; org scope via service connection or device + `organizationUnitId`; permissions `maintenance.request.*` / `maintenance.workorder.*`; `TenantContextFilter` maintenance routes; `MaintenanceRequestWorkOrderIntegrationTest`, `MaintenanceTenantIsolationIntegrationTest`; web `/admin/maintenance` list + work order detail/status history.
- **Technician assignment (FR-MNT-002 partial)**: `PATCH /api/v1/maintenance/work-orders/{id}/assignment`, `GET .../assignable-technicians` (org-scoped `maintenance.workorder.read`, membership, open WO counts); `AuthorizationApi` org-scoped permission helpers; `MaintenanceTechnicianAssignmentIntegrationTest`; web assign-technician form on work order detail.
- **Org aging breakdown UI (FR-PAY-007 partial)**: Payments admin loads `GET /api/v1/payments/receivables/aging/organization-breakdown` by parent org unit.
- **Inventory operations UI (FR-INV-002 / FR-INV-004 partial)**: `/admin/inventory` stock receipt/issue/transfer/adjustment forms (quantity items), serial receive form, recent movements list; gated by `inventory.movement.manage` / `inventory.serial.manage`.
- **Maintenance request create UI (FR-MNT-001 partial)**: `/admin/maintenance` form tied to service connections with `maintenance.request.create`.
- **Device serial stock link UI (FR-INV-004 partial)**: device detail links matching `IN_STOCK` serial unit to registry device (`inventory.serial.manage`); devices admin install form with connection picker (`device.install`).
- **Work order create UI (FR-MNT-001 partial)**: `/admin/maintenance` creates work order from open requests (`maintenance.workorder.manage`).
- **Field evidence (FR-MNT-004 partial)**: `V039` work order evidence, photo references, parts-used with inventory issue via `InventoryStockIssueApi`; `POST/GET /api/v1/maintenance/work-orders/{id}/evidence`; `MaintenanceWorkOrderEvidenceIntegrationTest`; web evidence form on work order detail.
- **Stock counts (FR-INV-005 partial)**: `V040` stock count sessions/lines; variance approval issues adjustment movement (maker-checker: approver ≠ creator); APIs under `/api/v1/inventory/stock-counts`; `StockCountVarianceIntegrationTest`, `StockCountTenantIsolationIntegrationTest`; web stock count workflow on `/admin/inventory`.
- **Stock count precision and closure (`V071`)**: Count lines match the four-decimal balance scale. Edits and review lock the tenant session and check location access. Matched submissions close directly. For pre-upgrade `SUBMITTED` matches, verify source quantities before choosing **Close matched count** in Inventory; previously rounded digits cannot be recovered. No automatic historical adjustments.
- **Preventive maintenance (FR-MNT-005 partial)**: `V041` `preventive_maintenance_schedules`; due/overdue reports and generate-work-order (one open WO per due); advances `next_due_at` on WO completion; `PreventiveMaintenanceScheduleIntegrationTest`, `PreventiveMaintenanceTenantIsolationIntegrationTest`; web due tasks + schedule create on `/admin/maintenance`.
- **Tenant file storage (FR-MNT-004 / API standards partial)**: `file` module; `V042` `stored_files`; `POST/GET /api/v1/files` with content validation; metadata in tenant export v30+ (bytes excluded); local/S3 backends; `aquasense-file://` evidence URIs; MinIO in Compose; web work order upload.
- **Stock count reject (FR-INV-005 partial)**: `POST .../stock-counts/{session}/lines/{line}/reject` with maker-checker; web reject action.
- **Support tickets (FR-SUP-001 partial)**: `helpdesk` module; `V043` `support_tickets`; `POST/GET /api/v1/support/tickets`; org-scoped staff create; `SupportTicketIntegrationTest`, `SupportTicketTenantIsolationIntegrationTest`; web `/admin/support`.
- **Support ticket lifecycle (FR-SUP-002 partial)**: `V044` assignment fields + `support_ticket_status_history` (RLS); `PATCH .../assignment`, `.../status`, `.../priority`; `GET .../status-history`; assignee must have tenant membership + org-scoped `support.ticket.read`; `SupportTicketLifecycleIntegrationTest`; web `/admin/support/[id]` manage actions + history.
- **Preventive schedule deactivate (FR-MNT-005 partial)**: `PATCH /api/v1/maintenance/preventive-schedules/{id}/status` (`ACTIVE`/`INACTIVE`; blocks deactivate when open preventive WO).
- **Support ticket links (FR-SUP-003 partial)**: `V045` `support_ticket_links`; `GET|POST|DELETE /api/v1/support/tickets/{id}/links`; validates customer/connection alignment; masks target details without module read permission; `BillingInvoiceQueryApi`, `MaintenanceWorkOrderQueryApi`; `SupportTicketLinkIntegrationTest`; web ticket detail link panel.
- **Customer self-service tickets & support SLA (FR-SUP-001, FR-SUP-004, FR-MNT-005 partial)**: `V046` `customer_user_links` + `support_tickets` SLA due timestamps; `/api/v1/me/support/tickets`; `CustomerSupportTicketIntegrationTest`, `SupportTicketSlaIntegrationTest`; preventive schedule deactivate UI on `/admin/maintenance`.
- **Customer portal (FR-POR-001 partial)**: `V047` portal self-read permissions; `portal` module `/api/v1/me/portal/account`, `/consumption`, `/invoices`, `/invoices/{id}`; cross-customer access blocked (404); `CustomerPortalIntegrationTest`; web `/portal` page.
- **Operational alerts (FR-ALT-001, FR-ALT-002)**: `V049` `alerts` + `alert_history` with RLS; `alert` module `/api/v1/alerts` (active `dedupeKey` deduplication, assign, acknowledge, escalate, resolve, history); `AlertIntegrationTest`; web `/admin/alerts`.
- **Reporting indicators (FR-REP-001)**: `V050` `report.dashboard.read`; `reporting` module `GET /api/v1/reports/indicators` (tenant-wide + org subtree reconciled against source records); `ReportingIndicatorsIntegrationTest`; web `/admin/reports`.
- **Audit immutability and secret redaction (FR-AUD-002)**: `V051` `trg_audit_logs_immutable` trigger blocking UPDATE/DELETE; `AuditSecretRedactor` redacting sensitive keys in `oldValues`/`newValues`; `GET /api/v1/audit-logs` (`audit.log.read`); `AuditImmutabilityAndRedactionIntegrationTest`.
- **Membership & role revocation (FR-IAM-007 partial)**: `DELETE /api/v1/platform/tenants/{id}/memberships/{userId}` (`REVOKED`) + `GET/DELETE /api/v1/user-roles` (`role.read`/`role.manage`); `MembershipAndRoleRevocationIntegrationTest`.
- **Reading lifecycle & corrections (FR-MET-001, FR-MET-005)**: `V052` reading statuses + `meter_reading_corrections` (`calculation_version`, `original_value`, `reason`, `actor_user_id`); `POST/GET /api/v1/telemetry/readings/{id}/correct|corrections`; `MeterReadingCorrectionIntegrationTest`.
- **Leak & unusual consumption detection (FR-MET-007)**: configurable tenant thresholds (`highConsumptionThresholdM3`, `leakMinFlowM3PerHour`), `POST /api/v1/telemetry/anomaly-check` raising deduplicated `HIGH_CONSUMPTION` / `POTENTIAL_LEAK` alerts via `AlertRaisingApi`; `ConsumptionAnomalyDetectionIntegrationTest`.
- **Customer portal service requests (FR-POR-002)**: `V053` `portal.request.self.*` permissions; `MaintenanceCustomerRequestApi` exposing request + linked work order progress; `GET/POST /api/v1/me/portal/service-requests`; web `/portal` service request form + progress table; `CustomerPortalIntegrationTest`.
- **Audit search & export (FR-AUD-004 partial)**: `GET /api/v1/audit-logs` filters (`action`, `resourceType`, `from`, `to`) + `GET /api/v1/audit-logs/export` (CSV); web `/admin/audit`; `AuditImmutabilityAndRedactionIntegrationTest`.
- **Manual meter readings (FR-MET-006 partial)**: `V054` `manual_meter_reading_submissions` + `telemetry.manual.{submit,approve}`; `manualReadingsRequireApproval` tenant setting; `POST/GET /api/v1/telemetry/manual-readings` + `approve`/`reject` with maker-checker & `aquasense-file://` evidence validation; telemetry module depends on `file :: api`; consumption intervals exclude `PENDING`/`REJECTED` readings; web manual submit + approval on `/admin/devices/[deviceId]`; `ManualMeterReadingIntegrationTest`.
- **Web navigation (UX partial)**: Home page work-area links; **Support** in admin nav; support admin SLA overdue queue (`GET /api/v1/support/tickets/sla/overdue`).
- **Customer portal support tickets (FR-SUP-001 partial)**: web `/portal` list/create/view via `/api/v1/me/support/tickets`; portal API client in `portal.ts`; `CustomerPortalIntegrationTest` exercises customer ticket flow + tenant/link isolation.
- **Customer portal IAM role (FR-IAM-003 / FR-POR partial)**: `AuthorizationService.ROLE_CUSTOMER_PORTAL` bootstrapped per tenant with `portal.*.self.*` + `support.ticket.self.*`; `CustomerPortalRoleBootstrapIntegrationTest`.
- **GIS foundation (FR-GIS-001 partial)**: `gis` module; `V055` geographic assets + service boundaries; point bbox query; GeoJSON validation; tenant RLS; `TenantContextFilter` includes `/api/v1/gis/`; `GeographicAssetIntegrationTest`, `GisTenantIsolationIntegrationTest`; web `/admin/gis`.
- **GIS map query & street map (FR-GIS-002, FR-GIS-003 partial)**: `GET /api/v1/gis/map/features` (bbox, org subtree, clustering, boundaries); `OrganizationHierarchyApi.listAllUnitIdsInTenant`; `GisMapFeatureIntegrationTest`; `MapViewer` street map on `/admin/gis` using Leaflet and configurable tiles (`NEXT_PUBLIC_MAP_TILE_URL`, default OpenStreetMap).
- **Telemetry ingestion replay (FR-IOT-007 partial)**: `V056` `quarantine_payload` + replay lifecycle on `telemetry_ingestion_failures`; permission `telemetry.replay` (tenant admin); `POST /api/v1/telemetry/ingestion-failures/{id}/replay|discard`; failure list includes replay metadata; `TelemetryIngestionReplayIntegrationTest`.
- **Geographic asset location history (FR-GIS-004 partial)**: `V057` immutable location history; INITIAL row on asset create; `PATCH /api/v1/gis/assets/{id}/location` + `GET .../location-history`; `GeographicAssetLocationHistoryIntegrationTest`.
- **Web telemetry replay (FR-IOT-007 partial)**: device detail replay/discard for `QUARANTINED` failures (`telemetry.replay` gated); API client + quarantine prefill.
- **Web GIS location history (FR-GIS-004 partial)**: `/admin/gis` asset row selection, history table, location correction form (`gis.asset.manage`).
- **Device-to-map sync (FR-GIS-002 partial)**: `V058` device install coordinates + `linked_device_id` on geographic assets; `PATCH /api/v1/devices/{id}/install-location`; `POST /api/v1/gis/sync/devices/{id}`; web device detail save location + sync (`gis.asset.manage`); `GisDeviceMapSyncIntegrationTest`.
- **Work-order-to-map sync (FR-GIS-002 partial)**: `V060` work order site coordinates + `linked_work_order_id`; `PATCH /api/v1/maintenance/work-orders/{id}/site-location`; `POST /api/v1/gis/sync/work-orders/{id}` via `maintenance :: api`; web work order detail site location + sync; `GisWorkOrderMapSyncIntegrationTest`.
- **Service-connection-to-map sync (FR-GIS-002 / FR-CUS-003 partial)**: `V061` connection service coordinates + `linked_service_connection_id`; optional lat/lon on `POST /api/v1/service-connections` and customer import connection row (publishes GIS auto-sync event); `PATCH /api/v1/service-connections/{id}/service-location`; `POST /api/v1/gis/sync/service-connections/{id}` via `customer :: api`; web `/admin/connections/[id]` location + sync; `GisServiceConnectionMapSyncIntegrationTest`; `ServiceConnectionIntegrationTest` create-with-coordinates.
- **GIS location auto-sync (FR-GIS-002 partial)**: `GeographicMapLinkLocationSavedEvent` on device/work-order/service-connection location save; `GisLocationAutoSyncListener` syncs when principal has `gis.asset.manage`; `GisLocationAutoSyncPermissionIntegrationTest`; manual sync endpoints retained.
- **Platform tenant lifecycle maker-checker (FR-TEN-002 / FR-IAM-009 partial)**: `V062` lifecycle requests; `aquasense.platform.tenant-lifecycle.requires-approval`; `GET/POST /api/v1/platform/tenant-lifecycle-requests` approve/reject; self-approval blocked; `PlatformTenantLifecycleApprovalIntegrationTest`; web pending approvals on `/platform/tenants`.
- **PostgreSQL RLS verification (KI-06 partial)**: `OrganizationRowLevelSecurityIntegrationTest` connects as `aquasense_app` and asserts tenant isolation across org/customer/device/support/alert/telemetry/billing/payment (through `payment_reconciliations`), audit (`audit_logs`), file, maintenance (including `work_order_evidence_photos`, `work_order_parts_used`), inventory, and GIS tables.
- **Tenant workload read UI (FR-TEN-005 partial)**: web `/admin/workload` usage vs caps (`tenant.settings.read`); `TenantWorkloadControllerIntegrationTest` for tenant workload API isolation.
- **Platform info lifecycle flag (FR-TEN-002 partial)**: `GET /api/v1/platform/info` exposes `tenantLifecycleRequiresApproval` for operator UX.
- **Platform lifecycle reject (FR-TEN-002 partial)**: web reject action on pending requests at `/platform/tenants`.
- **Support SLA visibility (FR-SUP-004 partial)**: web `SupportSlaPanel` on ticket detail; resolution due on overdue queue list.
- **Platform tenant admin UI (FR-TEN-001 / FR-REP-004 partial)**: web `/platform/tenants` for platform operators (create tenant, list, suspend/activate, national reporting opt-in/out); API client `platform-tenants.ts`.
- **Tenant data export (FR-TEN-004 partial)**: `TenantDataExportService`; `GET /api/v1/platform/tenants/{id}/export` (**format v44**: device credential metadata; **v43** GIS coordinates); `TENANT_DATA_EXPORT.md`; audited counts; `PlatformTenantDataExportIntegrationTest`; web Export JSON button.
- **Workload near-limit threshold (FR-TEN-005 partial)**: tenant `general.workloadQuotaNearLimitPercent` (default 80, clamp 50–99, `V064`); `TenantWorkloadQuotaService` reads via `TenantSettingsQueryApi`; `TenantWorkloadQuotaIntegrationTest`.
- **Audit log RLS (FR-AUD-001 / KI-06 partial)**: `V063` tenant isolation on `audit_logs` rows with `tenant_id`; verified under `aquasense_app` in `OrganizationRowLevelSecurityIntegrationTest`.
- **Tenant workload quotas (FR-TEN-005 partial)**: `TenantWorkloadQuotaService`; platform `PATCH/GET .../quotas` and `.../workload`; tenant `GET /api/v1/tenant/workload`; per-resource `resources[]` health (`OK` / `NEAR_LIMIT` at 80% / `AT_LIMIT`); enforcement on customers, connections, devices, memberships; tenant admins cannot patch `quotas` via settings (`TenantSettingsPolicyException`); web quota panel on `/platform/tenants` + tenant `/admin/workload` status badges; `TenantWorkloadQuotaIntegrationTest`.
- **Tenant suspension billing recovery (FR-TEN-002 partial)**: `SuspendedTenantRecoveryAccess` + `TenantContextFilter` path rules; suspended tenants may read billing/payments and record manual payments/allocations; other tenant APIs remain blocked until activate; `TenantSuspensionBillingRecoveryIntegrationTest`.
- **National reporting aggregates (FR-REP-004 partial)**: `V059` participating tenants + `report.national.read`; platform + tenant national indicator APIs; `PATCH /api/v1/platform/tenants/{id}/national-reporting` opt-out with audit; bootstrapped `NATIONAL_REPORT_VIEWER` role; `NationalReportingIntegrationTest`, `NationalReportingParticipantIntegrationTest`; web `/admin/national-reports` (permission-gated).
- **Report metadata (FR-REP-005 partial)**: `ReportingMetricCatalog`; operational + national indicator payloads expose freshness (`computedAt`), coverage, consumption/currency units, and metric definitions; `GET /api/v1/reports/metric-definitions`; web reports national pages show coverage and definitions.

- **Frontend Phase F1 foundation** (merged `origin/merga_brach`, 2026-12-18): unified `AppShell` (`admin` / `platform` / `portal` layouts); shared feedback and page header primitives; `useTenantPermissions` fail-closed on 401/403; membership-driven `ActiveTenantPicker`; Vitest + CI web job; `FRONTEND_IMPLEMENTATION_PLAN.md`.
- **Service connection status approval (FR-CUS-005 partial)**: `V066` + web pending queue (approve/reject); `ServiceConnectionStatusChangeApprovalIntegrationTest`.
- **Tenant export v45–v47 (FR-TEN-004 partial)**: status change requests, customer class fields, ownership history, connection assignment history; `PlatformTenantDataExportIntegrationTest`.
- **Tariff customer class & versioning (FR-BIL-001 partial)**: `V067`–`V068`; web tariff list/create + linear and tiered (two-block) version forms; `TariffPlanIntegrationTest`.
- **Customer account ownership (FR-CUS-006 partial)**: `V069`; web ownership transfer + history; `CustomerAccountOwnershipTransferIntegrationTest`.
- **FR-ORG-005 (partial)**: `V070` assignment APIs + web connection detail forms; `ServiceConnectionAssignmentIntegrationTest`.
- **KI-06 RLS**: status-change requests, invoice sequences, ownership history, assignment history, `tenant_memberships`, authorization tables (`roles`, `user_roles`, `role_permissions`), global `permissions` catalog reads, and `support_ticket_sequences` under `aquasense_app`.
- **FR-ORG-005 / FR-CUS-006 (tenant isolation)**: cross-tenant **403** on assignment history, assignment snapshot, and account ownership history APIs.

## Evidence

| Check | Result |
|---|---|
| Web `lint`, `typecheck`, `test`, `build` | **Passed** (2026-12-18, post-merge with collaborator F1 + feature UI; see TEST_REPORT) |
| Backend targeted tests (V066–V070, export v47, KI-06) | **Passed** (2026-12-18); full `./mvnw test` not re-run (local fork OOM risk) |

- **Customer import (FR-CUS-007 partial)**: `POST /api/v1/customers/import` + `POST /api/v1/customers/import/csv` (header row, quoted fields); max **200 rows** per request; row-level validation, tenant-scoped duplicate detection, optional connection per row (optional `serviceLatitude`/`serviceLongitude` CSV columns); `CustomerImportIntegrationTest`, `CustomerCsvImportParserTest`; web JSON + CSV import and downloadable template on `/admin/customers`.
- **Customer import access and reporting:** Templates reflect connection creation permission. Both formats check `connection.create` before processing a batch that includes connections. Customer-only batches still require only `customer.create`. The UI reports failed rows separately from individual validation messages.

## OIDC + tenant access (2026-12-19)

- JWT-backed user resolution for permissions and module access contexts; `TenantContextFilter` sets tenant before `OrganizationTenantAccessVerifier` membership queries (RLS).
- Exempt `GET /api/v1/users/me` and `/users/me/tenants` from `X-Tenant-ID`; `/users/me/permissions` requires tenant header.
- Web: fail-closed sidebar/home links when OIDC enabled; `useActiveTenantId` across admin + portal; `use-session-roles` for realm role hints (UI only).
- **FR-CUS-003/007**: optional service coordinates on connection create + customer import (JSON/CSV); integration tests.
- **FR-BIL-001 (partial)**: web tiered tariff create/version + tariff rules viewer.

## Frontend workspace (2026-12-19)

- Navigation, dashboard links and Ctrl/Cmd+K search share the same visibility rules. The OIDC sign-in screen exposes backend reachability without requesting tenant data. The header uses active memberships; switching tenants remounts module state.
- Monitoring (F2): tenant-scoped queries for indicators, national reports and quotas, organization filtering, reporting coverage and units, shared open alerts, API pagination for alerts/audit and redacted audit change inspection.
- Organization (F3): search visible units and their parents, add levels and units, edit units, confirm moves and activation changes. The backend remains responsible for hierarchy, scope and status validation.
- Auth.js: public-client PKCE + state, protected return paths, server-only access token handling and explicit expiry. Sign-out clears Auth.js and the local tenant choice before browser logout at Keycloak. A 401 stops workspace requests. The shell owns OIDC membership loading; the picker observes the same query and allows manual retry after a failed load.
- OIDC provisioning uses the unique identity-provider subject to handle concurrent first requests without duplicating accounts or reactivating inactive users. No migration or public Spring API change.
- Administration and core operations (F3–F4): permission-aware role and settings forms, platform lifecycle reviews and quotas, customer import, connections, meter installation and readings. Feature components under `apps/web/src/features/` share the form, table, drawer and dialog primitives.
- Finance (F5): billing periods, tariffs, charge previews, invoice issuance and adjustments, payment allocation, refunds and reconciliation. `financialRequest` negotiates `application/vnd.aquasense.decimal+json` for exact values, including portal invoices and reporting amounts, with a numeric-token fallback for older backends.
- Field and self-service (F6–F7): stock, maintenance, tickets, GIS and the portal use shared tenant-aware UI. The portal uses separate self-service permissions. Feature API clients share the authenticated transport, including file uploads and downloads.

## Next tasks

**Backend backlog**

1. Broaden KI-06 RLS spot-checks for remaining tenant tables (e.g. `users` table visibility, platform-scoped rows).
2. Optional: effective-dated `user_organization_assignments` (staff history) — not started.
3. GIS PostGIS in Compose/CI (KI-09); NRW/distribution domain scaffolding.
4. Mobile app (`apps/mobile`): Flutter customer and technician clients are implemented against the existing API. Device builds, live Keycloak sign-in, push notifications, payment checkout, and realm self-registration are not verified here. See `apps/mobile/README.md`.
4. **Configure later:** OQ-01/OQ-02 device/MQTT, OQ-07 live payment keys, OQ-06 destructive offboarding.

**Frontend (continued)**

1. Verify signed-in workflows against the configured Keycloak redirect origin with real memberships.
2. Exercise maker/checker workflows with separate identities, tenant changes and the customer portal with a linked customer. Component tests cover these areas with fixtures, not live tenant data.
3. Decide and validate the Keycloak refresh/idle policy before introducing silent session renewal. Sign-in is required after access expiry.

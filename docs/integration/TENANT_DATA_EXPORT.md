# Tenant data export bundle (FR-TEN-004)

Platform operators download a JSON attachment from `GET /api/v1/platform/tenants/{id}/export`.

## Format version

Current **`formatVersion`** is **47**. Consumers should read this field before interpreting collections.

## Collections (capped at 1,000 items each)

| Key | Description |
|-----|-------------|
| `tenant` | Tenant header (id, code, status, timezone, currency, contacts, national reporting flag) |
| `settings` | All `tenant_settings` rows, excluding the write-only `paymentSandboxCallbackSecret` field. Provision callback credentials separately after a restore. |
| `organizationLevels` / `organizationUnits` | Full hierarchy snapshot |
| `organizationLevelRules` | Parent/child level depth rules (codes, min/max depth; no user ids) |
| `customers` / `customerAccounts` / `customerAccountOwnershipHistory` / `serviceConnections` / `serviceConnectionOrganizationAssignmentHistory` / `serviceConnectionServiceAreaAssignmentHistory` | CRM subset (`customerAccounts` includes `billingCustomerClass` from V067; `customerAccountOwnershipHistory` effective-dated ownership from V069; `serviceConnections` includes `serviceBoundaryId` (V070) plus service-site coordinates from V061; assignment history effective-dated org/service-area from V070; no user ids in history rows) |
| `customerUserLinks` | Portal user-to-customer links (user id + status; no profile fields) |
| `serviceConnectionStatusHistory` | Connection lifecycle status transitions (no user ids) |
| `serviceConnectionStatusChangeRequests` | Maker-checker status change requests (FR-CUS-005 / V066; no user ids) |
| `devices` | Device registry fields including install-site coordinates (V058; no secrets) |
| `deviceInstallations` | Active/removed installs linked to connections (no credentials) |
| `deviceCredentials` | Per-device credential registry metadata (type, created/revoked times; **no** secrets or secret-store references) |
| `supportTickets` | Ticket header fields including assignee user id, created/resolved/closed timestamps, SLA due times (no reporter user id) |
| `supportTicketLinks` | Links to invoices, devices, or work orders (no user ids) |
| `supportTicketStatusHistory` | Ticket status transitions (no changer user id) |
| `invoices` | Issued invoice headers and balances |
| `invoiceItems` | Invoice line items (quantity, unit price, type) |
| `invoiceAdjustments` | Credit/debit adjustments (type, amount, reason, status; no user ids) |
| `workOrders` | Work order summary including site coordinates (V060) |
| `workOrderStatusHistory` | Work order status transitions (no user ids) |
| `workOrderFieldEvidence` | Field inspection/installation notes and timestamps (no recorder user id) |
| `workOrderEvidencePhotos` | Photo storage URI and caption per evidence row |
| `workOrderPartsUsed` | Parts issued from inventory for a work order (quantity, movement link) |
| `paymentTransactions` | Verified manual / provider payment headers |
| `paymentRefunds` | Refund amount, reason, status (no user ids) |
| `paymentRefundAllocations` | Reversed invoice amounts per refund |
| `paymentAllocations` | Invoice allocation amounts per payment |
| `paymentStatementBatches` | Provider statement imports (reference, period, provider; no importer user id) |
| `paymentStatementLines` | Statement line amounts and provider references (match status; no matcher user id) |
| `paymentReconciliations` | Linked payment ↔ statement reconciliation outcome (reference, discrepancy code; no operator user id) |
| `financialLedgerEntries` | Signed ledger movements (receivables/collections/refunds) |
| `billingPeriods` | Period name, dates, status |
| `billingBulkIssuanceJobs` | Bulk issuance job status, counters, paging config, timestamps (no creator user id) |
| `billingBulkIssuanceJobResults` | Per-connection outcome: issued/skipped/failed, reason, linked invoice id/number |
| `maintenanceRequests` | Request type, priority, status |
| `preventiveMaintenanceSchedules` | Preventive schedule title, interval, due dates, status (no credentials) |
| `tariffPlans` | Plan code, name, status, effective-from, optional `customerClass` (V067) |
| `tariffRules` | Tier bounds, unit price, fixed charge, calculation type |
| `alerts` | Alert type, severity, status, title, dedupe key |
| `alertHistory` | Alert lifecycle actions and status transitions (no user ids) |
| `meterReadings` | Validated reading value, unit, measured time, validation status (no raw MQTT payload) |
| `meterReadingCorrections` | Correction provenance: original/corrected values, units, reason, calculation version (no actor user id) |
| `geographicAssetLocationHistory` | GIS location changes: coordinates, source, accuracy, kind (no GeoJSON blob or user ids) |
| `geographicAssets` | Asset name, type, geometry kind, lat/lon, links to device/connection/work order (no GeoJSON/metadata blobs) |
| `serviceBoundaries` | Service-area polygon boundaries (GeoJSON polygon per boundary) |
| `stockCountSessions` | Physical inventory session status and location (no creator user id) |
| `stockCountLines` | Count lines, variances, approval outcome (no approver user id) |
| `stockMovements` | Receipts, issues, transfers, adjustments (quantity, reference; no performer user id) |
| `inventoryItems` | Item catalog code, name, category, UoM, serial flag, minimum stock, status |
| `stockLocations` | Warehouse/store locations tied to org units |
| `stockBalances` | On-hand quantity per item and location |
| `inventorySerialUnits` | Serialized unit numbers, locations, status, optional device link (no credentials) |
| `storedFiles` | File metadata (name, type, size, SHA-256, storage key/backend; no object bytes) |
| `telemetryIngestionFailures` | Rejected ingestion rows: device ids, failure code/detail, replay status, timestamps (no quarantine MQTT JSON, no user ids) |
| `manualMeterReadingSubmissions` | Manual reading approval rows: device/meter reading ids, evidence URI/notes, approval status, review timestamps (no submitter/reviewer user ids) |
| `platformTenantLifecycleRequests` | Platform suspend/activate approval queue rows: action, status, timestamps (no operator principals) |
| `tenantAuditLogs` | Tenant-scoped audit rows: action, resource, redacted old/new values, timestamp (no actor user id, IP, or correlation id) |
| `recordCounts` | Table row totals (may exceed exported item caps); includes CRM/org keys (`customers`, `customer_accounts`, `organization_levels`, `organization_units`, `organization_level_rules`, `tenant_settings`) and payment reconciliation tables (`payment_statement_batches`, `payment_statement_lines`, `payment_reconciliations`) |

Object byte payloads are **not** embedded in the JSON bundle; `storedFiles` carries metadata only for offboarding reconciliation. Quarantine payloads on `telemetry_ingestion_failures` are omitted from export. Offboarding deletion and retention rules remain blocked pending **OQ-06**.

## Audit

Each export records platform audit action `TENANT_DATA_EXPORTED` with collection counts.
# AquaSense — Frontend Implementation Plan

**Last updated:** 2026-12-19

**Target app:** `apps/web` (Next.js App Router, React 19, TypeScript, Tailwind CSS)  
**Backend authority:** `apps/backend` (Spring Boot 3.4.1 / Spring Modulith 1.3.1, `/api/v1/*`)

---

## Mandatory Engineering Conventions

Before implementing any frontend task:

1. **Sync & verify repository state first:** Check `git fetch origin` and `git status` for any new commits on GitHub (`origin/main`) before editing.
2. **Align with project docs & backend contracts:** Read `AGENTS.md`, `dev-guide.md`, `API_STANDARDS.md`, `SECURITY.md`, `docs/implementation/IMPLEMENTATION_STATUS.md`, and the matching backend controller/DTO before building UI against an endpoint.
3. **Reuse shared, dynamic components first:** Use `@/components/shared` (`DataTable`, `DynamicForm`, `SearchableSelect`, `OrganizationSelector`, `DateRangePicker`, `StatusBadge`, `StatisticsCard`, `ChartContainer`, `MapViewer`, `FileUploader`, `ConfirmationDialog`, `ApprovalDialog`, `DetailDrawer`, `AuditTimeline`, `NotificationCenter`, `PageHeader`, `ErrorAlert`, `TenantRequiredState`), `@/lib/hooks/use-tenant`, and `@/lib/api/*` instead of writing duplicate tables, forms, or fetch wrappers.
4. **Never rely on UI checks for security:** Permission checks (`useTenantPermissions`) control navigation and action visibility only; the backend enforces tenant isolation, org scope, and permissions.
5. **Verify every slice:** Run `npm run lint`, `npm run typecheck`, `npm test`, and `npm run build` in `apps/web`, and update `IMPLEMENTATION_STATUS.md` and `TEST_REPORT.md`.

---

## Ordered Implementation Phases (Simple → Complex)

**Integration update (2026-12-19):** F3–F7 now have working page implementations and focused component tests across administration, customer/connection/device workflows, finance, field operations, GIS and self-service. The phase list below describes targets, not an assertion of full acceptance. Live signed-in, multi-user and linked-customer validation remains open. See `TEST_REPORT.md` for executed checks.

The OIDC shell owns membership fetching. The picker observes it without a second automatic retry. Browser API clients use `lib/api/http.ts` for tenant headers and 401 handling. Use `financialRequest` for exact monetary JSON fields. Use `DataTable.serverPage` for server pagination, enabling local page filtering only with an explicit search control. Shared forms generate unique labels even when several forms reuse field names.

### Phase F1 — Shell, Shared Hooks & Test Foundation *(Completed 2026-12-18)*
1. **Unified `AppShell` layouts:** Single `src/app/admin/layout.tsx`, plus `src/app/platform/layout.tsx` and `src/app/portal/layout.tsx`; removed duplicate subfolder layouts (fixing double-nested `AppShell` on detail routes) and inline `<AppShell>` wrappers.
2. **Shared feedback & header primitives:** Added `PageHeader`, `ErrorAlert`, `SuccessBanner`, `TenantRequiredState`, `LoadingState`, and `EmptyState` to `@/components/shared`; updated `ActiveTenantPicker` for compact header layout with `useQuery` and manual UUID fallback; hardened `useTenantPermissions` to preserve `ApiError` status (never granting fallback visibility on `401`/`403`) and expose `isLoading`, `canAny`, `authDenied`, and `isFallback`.
3. **Security patch & frontend test harness:** Upgraded `next` / `eslint-config-next` to `15.5.31` (latest 15.x within ADR-0002; see `KI-02`), added Vitest + Testing Library + jsdom, added `npm test` to `.github/workflows/ci.yml`, and added 4 test files (15 tests).

### Phase F2 — Simple Read-Only & Monitoring Pages *(Implemented; signed-in browser validation pending)*
4. **Home Dashboard (`/`):** Permission-gated KPI summary (`StatisticsCard`) + `HomeModuleLinks` + backend status.
5. **Workload & Quotas (`/admin/workload`):** Migrate to `useQuery`, `PageHeader`, `StatisticsCard`, `StatusBadge`.
6. **Operational & National Reports (`/admin/reports`, `/admin/national-reports`):** Migrate to `useQuery`, `StatisticsCard`, `OrganizationSelector`, and `ChartContainer` (upgradeable to Apache ECharts).
7. **Audit Logs (`/admin/audit`) & Alerts (`/admin/alerts`):** Ensure unified `AppShell` layout, `DateRangePicker`, `DetailDrawer`/`AuditTimeline`, and `ConfirmationDialog`.

### Phase F3 — Governance & Administration
8. **Organization Hierarchy (`/admin/organization`):** Implemented with `useQuery`/`useMutation`, `DynamicForm` (Zod + RHF), searchable `DataTable`, and `ConfirmationDialog` for moves and status changes. Parent choices follow the backend's adjacent-depth rule, limited to visible units.
9. **Roles & Users (`/admin/roles`) & Tenant Settings (`/admin/settings`):** Maintain as reference implementations; add automated form/permission tests.
10. **Platform Tenants (`/platform/tenants`):** Split into `src/features/platform-tenants/` with `DataTable`, `DynamicForm`, `DetailDrawer` (quotas/workload), `ApprovalDialog` (maker-checker), and `ConfirmationDialog`.

### Phase F4 — Core Utility CRM & Device Lifecycle
11. **Customers (`/admin/customers`, `/admin/customers/[customerId]`):** Migrate list, registration, and JSON/CSV batch import to `DataTable`, `DynamicForm`, `FileUploader`, and `StatusBadge`.
12. **Service Connections (`/admin/connections`, `/admin/connections/[connectionId]`):** Migrate list, status transitions (`ConfirmationDialog`), history (`AuditTimeline`), and service location editor to `TanStack Query` + shared components.
13. **Devices & Meters (`/admin/devices`, `/admin/devices/[deviceId]`):** Split into `src/features/devices/` components (registry, install, credentials, readings/health, manual readings, quarantined replay).

### Phase F5 — Billing, Payments & Financial Ledger
14. **Billing & Tariffs (`/admin/billing`, `/admin/billing/invoices/[invoiceId]`):** Split into `src/features/billing/` (tariff plans, periods, charge preview, async bulk job polling, invoice detail with `ApprovalDialog` and `ConfirmationDialog`).
15. **Payments & Ledger (`/admin/payments`, `/admin/payments/[paymentId]`):** Migrate manual payment recording, allocations, refunds (`ApprovalDialog`), receivables aging (`OrganizationSelector` + `ChartContainer`), reconciliation, and ledger CSV export.

### Phase F6 — Field Operations, GIS & Support
16. **Inventory (`/admin/inventory`):** Split into `src/features/inventory/` (catalog/locations, movements, serialized stock, stock counts with maker-checker `ApprovalDialog`).
17. **Maintenance (`/admin/maintenance`, `/admin/maintenance/work-orders/[id]`):** Split requests, work orders, technician assignment (`SearchableSelect`), field evidence (`FileUploader`), and preventive schedules with `AuditTimeline`.
18. **Support (`/admin/support`, `/admin/support/[id]`):** Standardize ticket list, SLA overdue queue, linked records (`DetailDrawer`), and status history (`AuditTimeline`).
19. **GIS & Network (`/admin/gis`):** Standardize bbox/org filtering (`OrganizationSelector`), `MapViewer`, asset location history (`AuditTimeline`), and location correction (`DynamicForm`).

### Phase F7 — Customer Portal & OIDC End-to-End Hardening
20. **Customer Portal (`/portal`):** Refactor self-service overview, consumption, invoices, service requests, and support tickets with shared components and `TanStack Query`.
21. **OIDC & E2E Hardening (`FR-IAM-001`):** Admin, platform and portal routes use the shared Auth.js guard and protected return paths. PKCE, expiry, session filtering, membership retries and Keycloak sign-out have automated tests. Verify real login, token forwarding and logout with the procedure in `docs/operations/LOCAL_DEVELOPMENT.md` and add authenticated browser automation.

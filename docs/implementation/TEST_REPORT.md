# Test Report

**Last updated:** 2026-12-19  
**Build context:** Local web and backend verification (Next.js 15, Java 21, embedded PostgreSQL)

## Executed

| Component | Command | Environment | Result |
|---|---|---|---|
| Integrated backend | `./mvnw -o test -DargLine=-Xmx768m` | Java 21, test profile, embedded PostgreSQL | **PASS** 270 tests, zero failures, errors or skips. The first full run exposed a customer ↔ GIS module cycle. Moved the service-area lookup contract to the customer API, retained the GIS implementation and reran the complete suite, including `ModulithArchitectureTests` and service connection assignment tests. |
| Billing, payments and decimal JSON | `./mvnw -o test -Dtest=Billing*Test,BulkBillingTransactionIntegrationTest,Payment*Test,Tariff*Test,OrganizationRowLevelSecurityIntegrationTest#billingBulkIssuance*+paymentStatement*,CustomerPortalIntegrationTest,ReportingIndicatorsIntegrationTest,NationalReportingIntegrationTest -DargLine=-Xmx768m` | Java 21, embedded PostgreSQL | **PASS** 62 tests, none skipped. Includes PostgreSQL tenant binding, worker cleanup and wrong-tenant denial, duplicate dispatch, partial-page limits, currency mismatch persistence and opt-in decimal strings alongside numeric default responses. |
| Integrated frontend | `npm test -- --maxWorkers=2 --minWorkers=1 --testTimeout=20000`, `npm run typecheck`, `npm run lint`, `npm run build`, `npm run start` | Web, local production build with Spring OIDC | **PASS** 105 tests in 23 files. All 26 protected pages redirected anonymous requests with path and query intact; membership and payment proxies returned 401. API `UP`, Keycloak discovery and provider registration available. Authenticated sign-in callback and SSO logout require manual verification. |
| Customer import and connections | `./mvnw -o test -Dtest=CustomerImportIntegrationTest,CustomerCsvImportParserTest,CustomerIntegrationTest,CustomerAccountOwnershipTransferIntegrationTest,ServiceConnection*IntegrationTest,MembershipAndRoleRevocationIntegrationTest,GisServiceConnectionMapSyncIntegrationTest -DargLine=-Xmx768m` | Java 21, embedded PostgreSQL | **PASS** 26 tests, none skipped. Persisted membership without connection creation rights: JSON and CSV mixed batches return 403 without writing customers; customer-only imports succeed. Three validation errors on one row count as one failed row. |
| Customer, connection and device UI | `npm test -- --maxWorkers=2 --minWorkers=1 --testTimeout=20000`, `npm run typecheck`, `npm run lint`, `npm run build` | Web | **PASS** 104 tests in 23 files, including 17 focused tests. All six anonymous routes returned 307; customers proxy returned 401. Local OIDC API `UP`. No authenticated browser import performed. |
| Inventory UI and field routes | `npm test -- --maxWorkers=2 --minWorkers=1 --testTimeout=20000`, `npm run typecheck`, `npm run lint`, `npm run build` | Web | **PASS** 102 tests in 23 files. Two new inventory tests initially exposed a remounted action button while choices loaded. Stabilized the button; six focused tests and the full rerun passed. All six field routes redirected anonymous requests (307); stock count proxy returned 401. Authenticated browser workflows not exercised. |
| Inventory and V071 | `./mvnw -o test -Dtest=StockCountVarianceIntegrationTest,StockCountTenantIsolationIntegrationTest,StockMovementIntegrationTest,StockMovementTenantIsolationIntegrationTest,Inventory*IntegrationTest,OrganizationRowLevelSecurityIntegrationTest#stockCountSessionsAndLinesIsolatedUnderAquasenseAppRole,PlatformTenantDataExportIntegrationTest -DargLine=-Xmx768m` | Java 21, embedded PostgreSQL | **PASS** 14 tests, none skipped. Covers matched and mixed counts, old submissions, 0.0001 adjustments, excess precision, self-approval denial, duplicate review, tenant isolation and export. Local upgrade from V070 to V071 succeeded; API health `UP`. |
| Tenant settings and exports | `./mvnw -o test -Dtest=TenantSettingsControllerTest,TenantWorkloadQuotaIntegrationTest,PaymentSandboxCallbackIntegrationTest,TenantSettingsQueryServiceTest,PlatformTenantDataExportIntegrationTest,RoleDelegationIntegrationTest -DargLine=-Xmx768m` | Java 21, embedded PostgreSQL | **PASS** 20 tests, none skipped. Includes partial edits, cross-tenant denial, write-only callback credential, redacted export and unlimited quotas. |
| Web after settings changes | `npm test -- --maxWorkers=2 --minWorkers=1`, `npm run typecheck`, `npm run lint` | Vitest + jsdom, Next.js | **PASS** 100 tests across 23 files, including edited-field-only payloads, merged results and legacy credential filtering. Type check and lint passed. |
| Full-range consumption | `./mvnw -o test -Dtest=TelemetryBillingPeriodConsumptionIntegrationTest,TelemetryConnectionScopeIntegrationTest,CustomerPortalIntegrationTest,BillingChargePreviewIntegrationTest,BillingInvoiceIntegrationTest,BillingChargePreviewTenantIsolationIntegrationTest,ConsumptionAnomalyDetectionIntegrationTest -DargLine=-Xmx768m` | Java 21, embedded PostgreSQL | **PASS** 9 tests, none skipped. The 503-reading fixture verifies 501 eligible intervals, an anomaly across the fetch boundary, exclusion of a quarantined reading, and a bounded interval detail response. |
| Portal follow-up | `npm test -- src/features/portal/customer-portal.test.tsx src/app/admin/billing/page.test.tsx`, `npm run typecheck`, `npm run lint` | Web | **PASS** 14 targeted tests, including a new full-period consumption and excluded-volume display case. |
| Web integration | `npm run typecheck`, `npm run lint`, `npm test -- --maxWorkers=1 --minWorkers=1 --testTimeout=20000`, `npm run build` | Next.js 15.5.31, Vitest + jsdom | **PASS** 99 tests in 23 files across auth, shared components, F2–F7 routes and feature workflows. The first type check overlapped the billing migration; the final check passed. Fixed a select accessibility warning and reran lint cleanly. Rechecked 30 portal, monitoring, platform and shared tests after integrating the decimal reader. |
| Local production smoke | `npm run start` on `localhost:3000`, Spring `oidc` on `8080`, Keycloak on `8180` | HTTP checks and browser | **PASS** 26/26 anonymous protected routes returned 307 and preserved their path. Home, error, providers and session returned 200; unauthenticated membership proxy returned 401. Clicking Sign in from the filtered alerts deep link reached the Keycloak form with PKCE S256 and state. Anonymous Keycloak end-session URL accepted the home redirect. **Not verified:** credential submission, authenticated callback and live SSO sign-out with an active account. |
| Backend identity | `./mvnw -o test -Dtest=OidcUserProvisioningIntegrationTest,CurrentUserTenantsIntegrationTest,TenantMembershipAccessIntegrationTest,KeycloakJwtGrantedAuthoritiesConverterTest` | Java 21, embedded PostgreSQL | **PASS** 10 tests, none skipped. Includes concurrent first access for one identity. Restarted API health: `UP`. |
| Web | `npm run lint`, `npm run typecheck`, `npm test -- --maxWorkers=2 --minWorkers=1` | `apps/web`, Vitest + jsdom | **PASS** (2026-12-19, 25 tests in 7 files; API fixtures for scoped reports, tenant switching, hierarchy actions, pagination and OIDC fallback) |
| Web | `npm run build` | Next.js production build, temporary `.next/preview` output to avoid disturbing the existing server | **PASS** on rerun after the organization page replacement finished. Initial build overlapped replacement and failed at page collection. |
| Web smoke | Production preview on loopback port 3002, local Spring API | Browser at 1366×820 and 390×844, anonymous HTTP requests | **PASS** sign-in layout and API status; `/admin/reports`, `/portal`, `/platform/tenants` redirected (307); anonymous `/api/backend/users/me/tenants` returned 401. **Not run:** authenticated browser flows. Checked-in Keycloak redirect origin is `http://localhost:3000`. |
| Backend | `./mvnw test -Dtest=TenantMembershipAccessIntegrationTest,CurrentUserTenantsIntegrationTest,ReportingIndicatorsIntegrationTest,NationalReportingIntegrationTest,TenantWorkloadControllerIntegrationTest,AlertIntegrationTest,AuditImmutabilityAndRedactionIntegrationTest -DargLine=-Xmx768m` | Java 21, embedded PostgreSQL | **PASS** (2026-12-19, 17 tests, none skipped) |
| Backend | `./mvnw -o test -Dtest=OrganizationScopeIntegrationTest,OrganizationHierarchyIntegrationTest,TenantIsolationIntegrationTest -DargLine=-Xmx768m` | Java 21, embedded PostgreSQL | **PASS** (2026-12-19, 7 tests, none skipped) |
| Backend | `./mvnw test -Dtest=OrganizationRowLevelSecurityIntegrationTest#permissionsCatalogReadableUnderAquasenseAppRoleWithoutTenantIsolation+tenantMembershipsTableIsolatedUnderAquasenseAppRole,ServiceConnectionAssignmentIntegrationTest#rejectsCrossTenantAssignmentHistoryAccess,CustomerAccountOwnershipTransferIntegrationTest#rejectsCrossTenantOwnershipHistoryAccess` | Microsoft OpenJDK 21.0.13, embedded PostgreSQL | **PASS** (2026-12-19, KI-06 `permissions` + `tenant_memberships`; FR-ORG-005 / FR-CUS-006 cross-tenant 403) |
| Backend | `./mvnw test -Dtest=OrganizationRowLevelSecurityIntegrationTest#supportTicketSequencesTableIsolatedUnderAquasenseAppRole` | Microsoft OpenJDK 21.0.13, embedded PostgreSQL | **PASS** (2026-12-19, KI-06 `support_ticket_sequences` RLS) |
| Backend | `./mvnw test -Dtest=OrganizationRowLevelSecurityIntegrationTest#rolesTableIsolatedUnderAquasenseAppRole+userRolesTableIsolatedUnderAquasenseAppRole+rolePermissionsTableIsolatedUnderAquasenseAppRole` | Microsoft OpenJDK 21.0.13, embedded PostgreSQL | **PASS** (2026-12-19, KI-06 `roles` / `user_roles` / `role_permissions` RLS) |
| Backend | `./mvnw test -Dtest=TenantMembershipAccessIntegrationTest,CustomerImportIntegrationTest#importsCustomerWithConnectionCoordinates,CustomerImportIntegrationTest#importsConnectionCoordinatesFromCsv,ServiceConnectionIntegrationTest` | JDK 21, embedded PostgreSQL | **PASS** (2026-12-19, FR-TEN-003 `/users/me/permissions` + FR-CUS-007 import coords) |
| Web | `npm test -- src/components/layout/sidebar-nav.test.tsx` | Vitest | **PASS** (2026-12-19, OIDC fail-closed nav) |
| Backend | `./mvnw test -Dtest=CustomerImportIntegrationTest#importsCustomerWithConnectionCoordinates` | JDK 21, embedded PostgreSQL | **PASS** (2026-12-19, FR-CUS-007 import coords) |
| Web | `npm run typecheck` | `apps/web` | **PASS** (2026-12-19, portal + admin-nav tenant hook, tariff rules viewer) |
| Backend | `./mvnw test -Dtest=CustomerCsvImportParserTest` | Microsoft OpenJDK 21.0.13 | **PASS** (2026-12-19, CSV connection coordinates) |
| Backend | `./mvnw test -Dtest=ServiceConnectionIntegrationTest,CustomerCsvImportParserTest` | Microsoft OpenJDK 21.0.13, Zonky embedded PostgreSQL | **PASS** (2026-12-19, FR-CUS-003 optional coords on connection create + CSV import columns) |
| Web | `npm run lint && npm run typecheck && npm test && npm run build` | Node, `apps/web`, Next.js 15.5.31 + Vitest | **PASS** (2026-12-18, collaborator F1 merge + feature UI) |
| Backend | `./mvnw test -Dtest=ServiceConnectionAssignmentIntegrationTest,CustomerAccountOwnershipTransferIntegrationTest,PlatformTenantDataExportIntegrationTest,TariffPlanIntegrationTest` | JDK 21, Zonky embedded PostgreSQL | **PASS** (2026-12-18, V068–V070 + export v47) |
| Backend | `./mvnw test -Dtest=ServiceConnectionStatusChangeApprovalIntegrationTest` | JDK 21, Zonky embedded PostgreSQL | **PASS** (2026-12-18, FR-CUS-005 incl. reject) |
| Backend | `./mvnw test -Dtest=PlatformTenantDataExportIntegrationTest,OrganizationRowLevelSecurityIntegrationTest#deviceCredentialsTableIsolatedUnderAquasenseAppRole,OrganizationRowLevelSecurityIntegrationTest#paymentStatementLinesTableIsolatedUnderAquasenseAppRole` | JDK 21, Zonky embedded PostgreSQL | **PASS** (2026-12-18, FR-TEN-004 export **v44** device credential metadata; KI-06 `device_credentials` + `payment_statement_lines` RLS) |
| Backend | `./mvnw test -Dtest=PlatformTenantDataExportIntegrationTest,OrganizationRowLevelSecurityIntegrationTest#billingBulkIssuanceJobResultsTableIsolatedUnderAquasenseAppRole` | JDK 21, Zonky embedded PostgreSQL | **PASS** (2026-12-18, FR-TEN-004 export **v43** device install + work order site GIS; KI-06 `billing_bulk_issuance_job_results` RLS) |
| Backend | `./mvnw test -Dtest=PlatformTenantDataExportIntegrationTest` | JDK 21, Zonky embedded PostgreSQL | **PASS** (2026-12-18, FR-TEN-004 export **v42** service connection coordinates + FR-GIS-002) |
| Backend | `./mvnw test -Dtest=PlatformTenantDataExportIntegrationTest,SupportTicketLifecycleIntegrationTest` | JDK 21, Zonky embedded PostgreSQL | **PASS** (2026-12-18, FR-TEN-004 export **v41** + FR-SUP-002/004 ticket fields) |
| Backend | `./mvnw test -Dtest=PlatformTenantDataExportIntegrationTest,BillingBulkIssuanceJobIntegrationTest,OrganizationRowLevelSecurityIntegrationTest#billingBulkIssuanceJobsTableIsolatedUnderAquasenseAppRole` | JDK 21, Zonky embedded PostgreSQL | **PASS** (2026-12-18, FR-TEN-004 export **v40** + FR-BIL-008 bulk job + KI-06 RLS) |
| Backend | `./mvnw test -Dtest=PlatformTenantDataExportIntegrationTest,OrganizationRowLevelSecurityIntegrationTest` | JDK 21, Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v39** + KI-06 `work_order_field_evidence` RLS) |
| Backend | `./mvnw test` (full) | JDK 21, same workstation | **Not re-run** after v39 (fork OOM/paging-file); prior full suite **PASS** at v38 (**222** tests) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v38** payment/org rules + FR-CUS-007 row cap + KI-06 `payment_statement_batches` RLS, **222 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v36** recordCounts CRM/org + KI-06 RLS, **218 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v35** inventory serial units + KI-06 RLS, **216 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v34** tenant audit logs, **215 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v33** lifecycle requests + V065 RLS, **215 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v32** manual meter submissions + KI-06 RLS, **214 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v31** telemetry ingestion failures + KI-06 RLS, **213 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v30** stored file metadata, **212 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v29** service boundaries + KI-06 RLS, **212 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v28** inventory catalog/balances, **211 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v27** stock movements, **211 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v26** geographic assets, **211 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-17, customer CSV template download) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v25** support ticket status history, **211 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v24** stock counts + KI-06 RLS, **211 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v23** GIS location history + KI-06 RLS, **210 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v22** meter reading corrections, **209 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-CUS-007 CSV import API + parser tests, **209 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-17, customer CSV upload UI) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v21** preventive schedules + KI-06 RLS, **205 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v20** alert history + KI-06 **alert_history** RLS, **204 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v19** work order history + KI-06 **work_order_status_history** RLS, **203 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v18** ticket links + KI-06 **support_ticket_links** RLS, **202 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v17** refund allocations + KI-06 **payment_refund_allocations** RLS, **201 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v16** payment refunds + KI-06 **payment_refunds** RLS, **200 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v15** customer user links + KI-06 **customer_user_links** RLS, **199 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v14** invoice adjustments + KI-06 **invoice_adjustments** RLS, **198 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v13** connection status history + KI-06 RLS, **197 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-17, customer batch import UI) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v12** ledger entries + FR-CUS-007 web import, **196 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-CUS-007 customer import API + tenant isolation, **196 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v11** installs/allocations + KI-06 **device_installations** RLS, **195 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v10** tariff rules + KI-06 **meter_reading_corrections** RLS, **194 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v9** meter readings + KI-06 **tariff_rules** RLS, **193 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export **v8** invoice line items + KI-06 **invoice_items** RLS, **192 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export v7 + FR-TEN-005 near-limit setting + KI-06 ledger/tariff/support-history RLS, **191 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, KI-06 stored_files + stock_balances RLS, **182 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export v5 + KI-06 stock_movements/geographic_assets RLS, **180 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 export v4 + KI-06 maintenance/inventory RLS, **178 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-17, workload resource health types) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, KI-06 payment_transactions RLS, **175 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-005 workload health + KI-06 alerts RLS, **174 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-17, workload status badges) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, KI-06 meter_readings RLS, **172 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, KI-06 invoices RLS + FR-TEN-004 export v3, **171 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, KI-06 customer_accounts RLS + FR-TEN-004 export devices v2, **170 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, KI-06 devices RLS + tenant workload API/UI, **169 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-17, `/admin/workload` tenant usage) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, KI-06 support_tickets RLS + quota UI, **166 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-17, platform quota panel) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-005 workload quotas, **164 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, FR-TEN-004 tenant data export, **162 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-17, platform tenant export) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, organization_units RLS KI-06, **160 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-17, service_connections RLS + platform info lifecycle flag + web tenant create, **159 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-17, platform tenant create) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, customers RLS KI-06 + platform lifecycle reject UI, **158 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, platform lifecycle reject) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, platform tenant lifecycle maker-checker FR-TEN-002, **157 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, platform lifecycle approvals UI) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, RLS aquasense_app KI-06 + FR-SUP-004 SLA UI, **155 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, support SLA panel) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, tenant suspension billing recovery FR-TEN-002, **154 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, platform tenants admin UI) | **PASS** |
| Web | `npm run build` | Node 20.x, `apps/web` | **PASS** (prior session) |
| Web | `npm run typecheck` | `apps/web` | **PASS** |
| Web | `npm run lint` | `apps/web` | **PASS** |
| Web | `npm run build` | `apps/web` (2026-12-15, org admin page) | **PASS** |
| Web | `npm run typecheck` + `npm run build` | `apps/web` (2026-12-15, Auth.js OIDC) | **PASS** |
| Web | `npm run typecheck` + `npm run build` | `apps/web` (2026-12-15, permission-aware nav) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, national reporting FR-REP-004, **144 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, report metadata FR-REP-005) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, national reporting opt-out FR-REP-004, **152 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, GIS auto-sync UI hints) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, GIS location auto-sync FR-GIS-002, **150 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, device install auto-sync hint) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, national read delegation FR-REP-004, **149 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, national reports tenant permission UI) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, service connection map sync FR-GIS-002, **146 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, connection detail location + map sync) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, work order map sync FR-GIS-002, **145 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, work order site location + map sync) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, report metadata FR-REP-005, **144 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, national reports page) | **PASS** |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, device install location + map sync) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, telemetry ingestion replay FR-IOT-007, **140 tests**) |
| Backend | `./mvnw test` | JDK 21 (Microsoft OpenJDK 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, GIS map features API + clustering, **138 tests**) |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, device ingestion replay + GIS location history) | **PASS** |
| Web | `npm run typecheck` | `apps/web` (2026-12-16, home module links, support nav + SLA overdue) | **PASS** |
| Web | `npm run lint` + `npm run typecheck` | `apps/web` (2026-12-16, `/admin/devices/[deviceId]` manual readings UI) | **PASS** |
| Backend | `./mvnw test` | JDK 21 (Temurin 21.0.13), Zonky embedded PostgreSQL | **PASS** (2026-12-16, audit search & export FR-AUD-004, **128 tests**) |
| Web | `npm run lint` + `npm run typecheck` | `apps/web` (2026-12-16, `/admin/audit` UI) | **PASS** |
| Web | `npm run typecheck` | `apps/web` (inventory admin) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (maintenance admin) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (payments org breakdown + maintenance assign) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (inventory movements + maintenance request create) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (transfer/adjustment, serial link, WO create) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (work order field evidence UI) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (org-scoped receivables aging) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (payments receivables aging) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (invoice balance in list) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (adjustment approval) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (payment detail page) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (payments admin) | **PASS** (2026-12-16) |
| Web | `npm run typecheck` | `apps/web` (billing admin) | **PASS** (2026-12-15) |
| Web | `npm run typecheck` | `apps/web` (invoice adjustments UI) | **PASS** (2026-12-15) |
| Web | `npm run typecheck` | device detail readings | **PASS** (2026-12-15) |
| Web | `npm run typecheck` + `npm run build` | connection detail + routes | **PASS** |
| Web | `npm run typecheck` | connection billable consumption card | **PASS** (2026-12-15) |

### Backend test classes (120 tests)

| Test class | Purpose |
|---|---|
| `AquaSenseApplicationTests` | Application context + Flyway |
| `ModulithArchitectureTests` | Module boundary verification |
| `PlatformControllerWebMvcTest` | Public platform info |
| `PlatformTenantControllerTest` | Platform tenant API auth + create |
| `CustomerImportIntegrationTest` | FR-CUS-007 batch import partial success, duplicates, tenant isolation, 200-row cap (JSON + CSV) |
| `PlatformTenantDataExportIntegrationTest` | FR-TEN-004 platform JSON export v44 (credential metadata + GIS link ids); tenant admin denied |
| `OrganizationRowLevelSecurityIntegrationTest` | KI-06 `work_order_status_history` + maintenance/payments under `aquasense_app` (36 cases) |
| `TenantWorkloadQuotaIntegrationTest` | FR-TEN-005 quota patch, workload snapshot, customer create 422 at cap |
| `TenantWorkloadControllerIntegrationTest` | Tenant `GET /api/v1/tenant/workload`; header mismatch 403; missing context 400 |
| `TenantSettingsControllerTest` | Tenant settings defaults, patch, isolation |
| `TenantIsolationIntegrationTest` | Cross-tenant + platform operator denial |
| `OrganizationRowLevelSecurityIntegrationTest` | `aquasense_app` + `app.tenant_id` RLS on core tenant tables including billing, payments, `stored_files`, inventory balances/movements, and `geographic_assets` |
| `OrganizationHierarchyIntegrationTest` | Move, hierarchy queries, cycle rejection |
| `TenantLifecycleAuditIntegrationTest` | Audit rows on tenant suspend/activate |
| `PlatformTenantLifecycleApprovalIntegrationTest` | Maker-checker suspend/activate when `requires-approval=true` |
| `TenantSuspensionBillingRecoveryIntegrationTest` | Suspended tenant billing reads + payment paths; mutations blocked until activate |
| `TenantMembershipAccessIntegrationTest` | DB membership grants tenant API access |
| `PlatformTenantMembershipControllerTest` | Platform operator grants membership |
| `RolePermissionIntegrationTest` | Permission catalog, default roles, org endpoint enforcement |
| `RoleDelegationIntegrationTest` | Delegation limits, tenant settings manage gate |
| `OidcUserProvisioningIntegrationTest` | JWT bearer auth + user profile provisioning (`test` + `oidc` profiles) |
| `OrganizationScopeIntegrationTest` | Subtree role scope denies sibling organization unit access |
| `CurrentUserTenantsIntegrationTest` | Lists active tenant memberships for authenticated user |
| `CustomerIntegrationTest` | Customer registration, default account, search, tenant isolation |
| `ServiceConnectionIntegrationTest` | Service connection registration with org unit |
| `DeviceRegistrationIntegrationTest` | Device registration and tenant isolation |
| `DeviceInstallationIntegrationTest` | Install, credential provision, removal and re-install |
| `DeviceCredentialRevocationIntegrationTest` | Credential revoke without secret leakage in API |
| `TelemetryIngestionIntegrationTest` | Reading ingest, dedupe (200 on duplicate), and last_seen update |
| `TelemetryIngestionReplayIntegrationTest` | Quarantine on validation failure; replay creates reading; discard; non-replayable 409 |
| `GeographicAssetLocationHistoryIntegrationTest` | INITIAL history on create; PATCH location records CORRECTION with source/accuracy |
| `GisDeviceMapSyncIntegrationTest` | Install location + sync creates linked METER asset; resync idempotent |
| `NationalReportingIntegrationTest` | Tenant user denied; platform operator receives national aggregates |
| `TelemetryValidationIntegrationTest` | Rejects invalid readings (400) including negative sequence; no meter rows persisted |
| `TelemetryConnectionScopeIntegrationTest` | Lists readings by `serviceConnectionId` via active installation |
| `TelemetryProvenanceIntegrationTest` | Simulator channel/raw payload; out-of-order measuredAt |
| `TelemetryTenantIsolationIntegrationTest` | Cross-tenant reading list and ingestion summary denied (404) |
| `TelemetryIngestionSummaryIntegrationTest` | Ingestion summary lag/counts; measuredAt range; consumption intervals |
| `BillingPeriodIntegrationTest` | Create, get, list, and close billing period |
| `BillingPeriodTenantIsolationIntegrationTest` | Cross-tenant billing period access denied |
| `TariffPlanIntegrationTest` | Create, list, and get tariff plan with linear rule |
| `TariffPlanTenantIsolationIntegrationTest` | Cross-tenant tariff plan access denied |
| `BillingTieredTariffIntegrationTest` | Tiered block tariff on charge preview |
| `BillingTieredTariffInvoiceIntegrationTest` | Tiered tariff applied on issued invoice |
| `TariffConsumptionChargeCalculatorTest` | Linear and tiered charge math |
| `TenantSettingsQueryServiceTest` | Parses and clamps `deviceOfflineThresholdHours` |
| `BillingChargePreviewIntegrationTest` | Linear charge preview from consumption and tariff |
| `BillingChargePreviewTenantIsolationIntegrationTest` | Cross-tenant tariff denied on preview |
| `BillingInvoiceIntegrationTest` | Issue invoice with line items, duplicate 409, closed period 422 |
| `BillingInvoiceTenantIsolationIntegrationTest` | Cross-tenant period/connection denied on issue |
| `BillingIssuanceExceptionIntegrationTest` | Exception report for uninvoiced / no-meter connections |
| `BillingBulkInvoiceIntegrationTest` | Bulk issue issues eligible connections; idempotent skip |
| `BillingBulkInvoiceTenantIsolationIntegrationTest` | Cross-tenant billing period denied on bulk issue |
| `BillingBulkIssuanceJobIntegrationTest` | Sync and `asyncJob` bulk issuance with persisted per-connection results |
| `BillingBulkIssuanceJobTenantIsolationIntegrationTest` | Cross-tenant bulk job access denied |
| `BillingInvoiceCancellationIntegrationTest` | Cancel then re-issue; duplicate cancel 409 |
| `BillingInvoiceCancellationTenantIsolationIntegrationTest` | Cross-tenant cancel denied |
| `BillingInvoiceRebillReferenceIntegrationTest` | Issue with invalid period/tenant context denied |
| `BillingInvoiceRebillReferenceTenantIsolationIntegrationTest` | Cross-tenant rebill reference denied |
| `BillingInvoiceAdjustmentIntegrationTest` | Credit/debit adjustments update `balanceDue`; blocked on cancelled invoice |
| `BillingInvoiceAdjustmentTenantIsolationIntegrationTest` | Cross-tenant adjustment access denied |
| `BillingInvoiceAdjustmentApprovalIntegrationTest` | Pending adjustments; maker-checker approve; balance due after apply |
| `BillingInvoiceAdjustmentRejectIntegrationTest` | Reject pending adjustment; balance due unchanged |
| `PaymentSandboxCallbackIntegrationTest` | HMAC sandbox callback records payment; duplicate 200; invalid signature 401 |
| `PaymentReceivablesAgingIntegrationTest` | Aging buckets; collections summary for period; customer filter |
| `PaymentReceivablesOrganizationScopeIntegrationTest` | Org-scoped aging and collections; subtree service-connection filter |
| `InventoryItemIntegrationTest` | Item catalog create; cross-tenant header denied |
| `InventoryStockLocationIntegrationTest` | Stock location tied to organization unit |
| `StockMovementIntegrationTest` | Receipt/issue/transfer balances; serial item rejection; insufficient stock |
| `StockMovementTenantIsolationIntegrationTest` | Cross-tenant balance listing denied |
| `StockCountVarianceIntegrationTest` | Approved variance adjusts balance; session closed |
| `StockCountTenantIsolationIntegrationTest` | Stock count list denied on tenant header mismatch |
| `PreventiveMaintenanceScheduleIntegrationTest` | Due task once; WO completion advances schedule |
| `PreventiveMaintenanceTenantIsolationIntegrationTest` | Preventive schedule list tenant header isolation |
| `StoredFileUploadIntegrationTest` | Image upload returns aquasense-file storage URI |
| `StoredFileTenantIsolationIntegrationTest` | File metadata tenant header isolation |
| `SupportTicketIntegrationTest` | Staff creates and lists support ticket |
| `SupportTicketLifecycleIntegrationTest` | Assign, escalate priority, resolve/close, status history |
| `SupportTicketLinkIntegrationTest` | Link invoice to ticket; list with display label |
| `SupportTicketTenantIsolationIntegrationTest` | Support ticket list tenant header isolation |
| `InventorySerialDeviceLinkIntegrationTest` | Serial receive; link to device with matching serial |
| `MaintenanceRequestWorkOrderIntegrationTest` | Maintenance request from connection; work order lifecycle and status history |
| `MaintenanceTenantIsolationIntegrationTest` | Cross-tenant maintenance list denied |
| `MaintenanceTechnicianAssignmentIntegrationTest` | Rejects non-member assignee; lists assignable technicians |
| `MaintenanceWorkOrderEvidenceIntegrationTest` | Evidence with photo ref and parts issue reduces stock balance |
| `PaymentReceivablesTenantIsolationIntegrationTest` | Receivables aging denied when tenant header mismatches membership |
| `PaymentRefundIntegrationTest` | Allocation reversal; unapplied refund; pending refund maker-checker approve |
| `PaymentRefundTenantIsolationIntegrationTest` | Cross-tenant refund denied |
| `PaymentFinancialLedgerIntegrationTest` | Ledger entries; reconciliation; CSV export includes receivable/collection rows |
| `PaymentFinancialLedgerTenantIsolationIntegrationTest` | Ledger list denied on tenant header mismatch |
| `PaymentStatementReconciliationIntegrationTest` | Statement import/match discrepancies; per-payment reconcile; cross-tenant batch 404 |
| `BillingVatPolicyIntegrationTest` | Tenant VAT applied on charge preview and issued invoice |
| `ManualPaymentIntegrationTest` | Manual payment allocates to invoice; idempotency; cancel blocked after pay |
| `ManualPaymentTenantIsolationIntegrationTest` | Cross-tenant payment access denied |
| `PaymentUnappliedAllocationIntegrationTest` | Manual payment without allocations; list unapplied; allocate across invoices |
| `BillingInvoiceCustomerListIntegrationTest` | Invoice list filtered by `customerId`; rejects conflicting filters |
| `TelemetryBillingPeriodConsumptionIntegrationTest` | Consumption totals scoped by `billingPeriodId` |

## CI

GitHub Actions workflow runs backend tests against Postgres 16 service (`CI_USE_LOCAL_POSTGRES`). Not re-run from this agent session.

## Notes

- Local tests use embedded PostgreSQL (Zonky), not Docker Compose.
- RLS policies are applied in migrations; default integration tests connect as `aquasense_app` with Flyway on `postgres`. Set `AQUASENSE_TEST_USE_POSTGRES_SUPERUSER=true` to restore superuser bypass. `OrganizationRowLevelSecurityIntegrationTest` still adds direct JDBC RLS coverage.
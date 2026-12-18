# Known Issues and Limitations

**Last updated:** 2026-12-18 (KI-06 payment reconciliations + work order evidence photos)

| ID | Severity | Description | Workaround |
|---|---|---|---|
| KI-01 | Low | JDK 21 not on system PATH by default | Use `.jdk/jdk-21.0.13.1+2` or install Temurin 21; CI uses Java 21 |
| KI-02 | Low | `next@15.1.3` npm audit advisory | Plan patch upgrade during UI hardening |
| KI-03 | Info | Dev Postgres init script embeds default password for `aquasense_app` | Development only |
| KI-04 | Info | Production OIDC path implemented (`oidc` profile + web Auth.js); default local run still uses HTTP Basic dev users | Use Keycloak + `oidc` profile per `docs/operations/LOCAL_DEVELOPMENT.md` |
| KI-05 | Low | Dev `TENANT_{uuid}` authorities and `DEV_TENANT_MEMBER` still supported for local/tests alongside `tenant_memberships` | Remove when OIDC-only path is default |
| KI-06 | Low | RLS spot-checked for tenant/org (`tenant_settings`, `organization_level_rules`, customers/accounts/levels/units), billing (`invoice_items`, `invoice_adjustments`, `billing_bulk_issuance_jobs`, `billing_bulk_issuance_job_results`), `customer_user_links`, devices, `device_credentials`, `service_connection_status_history`, `tariff_rules`, `meter_reading_corrections`, `manual_meter_reading_submissions`, `platform_tenant_lifecycle_requests` (`V065`), payments (`payment_refunds`, `payment_refund_allocations`, allocations, `payment_statement_batches`, `payment_statement_lines`, `payment_reconciliations`), ledger, telemetry (`telemetry_ingestion_failures`), `support_ticket_links`, `support_ticket_status_history`, support history, audit (`V063`), file, maintenance (`work_order_status_history`, `preventive_maintenance_schedules`), inventory (`stock_count_sessions`, `stock_count_lines`, `inventory_serial_units`), maintenance (`work_order_field_evidence`, `work_order_evidence_photos`), GIS (`geographic_assets`, `geographic_asset_location_history`, `service_boundaries`), alerts, and `alert_history` via `OrganizationRowLevelSecurityIntegrationTest`; remaining tenant tables may rely on app-layer tests only | Extend RLS integration coverage as modules evolve |
| KI-07 | Info | Tenant lifecycle maker-checker is opt-in (`AQUASENSE_TENANT_LIFECYCLE_REQUIRES_APPROVAL`); default remains immediate suspend/activate in dev | FR-TEN-002 |
| KI-08 | Info | Device credential revoke uses `LoggingDeviceSecretStore` (no Vault/MinIO integration) | Replace with production secret backend when infrastructure is available |
| KI-09 | Info | Embedded test PostgreSQL lacks PostGIS; GIS stores points as lat/lon and vectors/boundaries as GeoJSON | Use `postgis/postgis` in Compose/CI for native `GEOGRAPHY` columns and spatial indexes when FR-GIS-003 matures |
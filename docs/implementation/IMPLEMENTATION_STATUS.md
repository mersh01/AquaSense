# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 5 in progress (devices)

## Summary

| Phase | Status |
|---|---|
| 4 — Customers & connections | **Complete** (deferred: PostGIS, documents, import) |
| 5 — Devices | **In progress** — installations + credential refs |

## Completed (this iteration)

- **`V013`**: `device_installations`, `device_credentials` (secret references only), permissions `device.install` / `device.credential.provision`.
- **FR-DEV-003**: Install/remove device on service connection; history via non-destructive `REMOVED` rows; org manage scope.
- **FR-DEV-002 (partial)**: Provision MQTT credential stores `aquasense://...` reference; API never returns secrets.
- **Service connections**: `organizationUnitId` list filter (combinable with other filters).
- **`ServiceConnectionQueryApi`** for cross-module connection lookup.
- **Web**: device install + provision actions on devices admin.

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (37 tests) |
| Web `typecheck` + `build` | **Passed** |

## Next tasks

1. External secret store integration (Vault/MinIO) for real credential provisioning.
2. **FR-DEV-004** formal replacement workflow UI + meter assignment history views.
3. **FR-DEV-005** `last_seen_at` updates from telemetry pipeline (Phase 6).
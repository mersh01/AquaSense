# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 4 largely complete; **Phase 5 started** (device registry)

## Summary

| Phase | Status |
|---|---|
| 0–3 | **Substantially complete** |
| 4 — Customers & connections | **Core exit criteria met** (documents/import deferred) |
| 5 — Devices | **In progress** — FR-DEV-001 foundation |

## Completed (this iteration)

- **Customer detail**: accounts + service connections (`customerId` filter).
- **`V012`**: `device_models` catalog, tenant `devices` + RLS, `device.*` permissions.
- **Device module**: list/register/get/patch APIs, seed model `AS-WM-100`.
- **Web**: `/admin/devices`, customer detail connections section, **Devices** nav.

## Phase 4 notes

Exit criteria satisfied for register/manage customers, connections on org units, tenant isolation (integration tests). Outstanding: PostGIS, documents, import, formal workflow approvals.

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (36 tests) |
| Web `typecheck` + `build` | **Passed** |

## Next tasks

1. **FR-DEV-003** `device_installations` linking device to service connection.
2. **FR-DEV-002** credential provisioning (secret references, no plaintext).
3. Connection filter by org unit in list API (service-area filtering).
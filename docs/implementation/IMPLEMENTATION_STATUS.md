# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 4 in progress (customers & connections)

## Summary

| Phase | Status |
|---|---|
| 0–3 | **Substantially complete** (deferred: OIDC CI smoke, async tenant jobs) |
| 4 — Customers & connections | **In progress** |

## Phase 4 completed (this iteration)

- **`V010`**: `customer_accounts`, `service_connections` (text `service_address`; PostGIS `location` deferred).
- **Default account** on customer registration (`{customerNumber}-A1`, type `WATER`).
- **APIs**: `GET/POST /customers/{id}/accounts`, `GET/POST /service-connections` with org-unit scope on create.
- **Customer search**: `q`, `status`, `customerType`, `organizationUnitId` on `GET /customers`.
- **Permissions**: `connection.read/create/update` on tenant roles.
- **Tests**: `ServiceConnectionIntegrationTest`, extended `CustomerIntegrationTest`.

## Previously (Phase 4)

- `V009` customers, admin UI, `CustomerIntegrationTest`.

## Remaining (Phase 4)

| Item | Status |
|---|---|
| PostGIS connection location | Deferred until PostGIS in CI/dev DB |
| Connection lifecycle workflows (FR-CUS-005) | Not started |
| Service-area filtering UX | Partial (API filter by org unit) |
| Customer documents | Not started |

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (35 tests) |
| Web `typecheck` + `build` | **Passed** |

## Next tasks

1. Connection update/status transitions and history (FR-CUS-005 partial).
2. Web UI for service connections.
3. `customer_accounts` detail on customer profile in UI.
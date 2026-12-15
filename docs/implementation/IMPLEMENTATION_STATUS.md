# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 5–6 in progress

## Summary

| Phase | Status |
|---|---|
| 5 — Devices | **In progress** (core registry, install, credentials) |
| 6 — Telemetry | **Started** — HTTP ingestion path (MQTT bridge deferred) |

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

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (43 tests) |
| Web `typecheck` + `build` | **Passed** |

## Next tasks

1. MQTT/EMQX bridge (blocked on OQ-02; use simulator until confirmed).
2. Ingestion lag metrics / observability (FR-IOT-006 remainder).
3. Extended protocol validation (schema versioning, sequence rules).
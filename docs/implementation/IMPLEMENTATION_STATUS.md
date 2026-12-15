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
- **Telemetry module**: ingest by registry `externalDeviceId`, dedupe by `message_id`, updates `last_seen_at`.
- **`DeviceQueryApi` / `DeviceTelemetryApi`** for modulith-safe cross-module calls.
- **Tests**: `TelemetryIngestionIntegrationTest`.

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (39 tests) |
| Web `typecheck` + `build` | **Passed** |

## Next tasks

1. MQTT/EMQX bridge to `telemetry.ingest` (hardware protocol).
2. Ingestion failure/quarantine tables (FR-IOT-002/006).
3. Device detail: recent readings list in web UI.
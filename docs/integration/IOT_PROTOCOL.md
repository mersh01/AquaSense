# IoT Hardware Integration — Protocol Status

**Status:** Awaiting hardware specification (Phase 0 blocker)  
**Last updated:** 2026-12-15

## Purpose

Document **confirmed** smart water meter behavior separately from proposed server-side ingestion. Do not implement production device adapters until this file contains verified fields.

## Confirmed (from repository)

- A physical smart water meter exists (per README and SRS).
- No firmware, MQTT topic layout, payload JSON/protobuf schema, or authentication material is present in this repository.

## Proposed server pipeline (from ARCHITECTURE.md)

```text
Meter → authenticated transport → ingestion service → validation → durable store → ERP metering module
```

Transport is **proposed** as MQTT via EMQX (IF-05) — **not confirmed**.

## Required inputs from hardware team

| Topic | Needed for |
|---|---|
| Device identity format | FR-DEV-001, FR-IOT-001 |
| Credential provisioning / rotation | FR-DEV-002 |
| Payload schema and units | FR-IOT-002, FR-MET-002 |
| Message deduplication key | FR-IOT-004 |
| Clock skew and offline batch behavior | FR-IOT-005 |
| Supported remote commands and ack semantics | FR-DEV-007, BR-13 |

## Development approach until hardware is available

- Use a **clearly labeled simulator** with a documented adapter interface.
- Simulator success does **not** satisfy FR-IOT acceptance for production.

### HTTP simulator (implemented)

| Item | Value |
|---|---|
| Endpoint | `POST /api/v1/telemetry/simulator/readings` |
| Auth | Tenant member with `telemetry.ingest`; tenant from `X-Tenant-ID` / membership (not from payload) |
| Body | Same JSON as `POST /api/v1/telemetry/readings` |
| Storage | `ingestion_channel = SIMULATOR`; canonical request JSON stored in `meter_readings.raw_payload` with `payload_sha256` |
| Production ingest | `POST /api/v1/telemetry/readings` sets `ingestion_channel = HTTP_API`; optional `rawPayload` JSON for provenance |

MQTT adapter will call the same ingestion service with `ingestion_channel = MQTT` when EMQX integration is confirmed (OQ-02).

## Related documents

`srs.md` §3.6; `ARCHITECTURE.md` §8; `OPEN_QUESTIONS.md` OQ-01, OQ-02.
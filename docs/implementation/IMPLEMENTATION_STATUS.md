# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 5 in progress (devices)

## Summary

| Phase | Status |
|---|---|
| 4 — Customers & connections | **Complete** (deferred items documented) |
| 5 — Devices | **In progress** — registry, install, credentials |

## Completed (this iteration)

- **`V014`**: `device.credential.revoke` permission.
- **Credential lifecycle**: list credentials, revoke API (`DeviceSecretStore` port + logging stub), no secrets in API responses.
- **Installation history**: list by `deviceId` or `serviceConnectionId`.
- **Web**: `/admin/devices/[deviceId]` — installation history + credential revoke.
- **Device API**: `lastSeenAt` exposed on device responses (telemetry update deferred).

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (38 tests) |
| Web `typecheck` + `build` | **Passed** |

## Next tasks

1. Vault/MinIO-backed `DeviceSecretStore` (see KI-08).
2. Connection detail page with installation history by `serviceConnectionId`.
3. Phase 6 telemetry ingestion for `last_seen_at` (FR-DEV-005).
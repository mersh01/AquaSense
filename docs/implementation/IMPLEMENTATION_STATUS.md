# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 3 in progress (OIDC provisioning, settings authz, delegation)

## Summary

| Phase | Status |
|---|---|
| 0–1 | **Complete** |
| 2 — Tenancy & organization | **Complete** (async tenant context deferred) |
| 3 — Identity & authorization | **In progress** |

## Phase 3 completed (this iteration)

- **`OidcUserProvisioningListener`**: syncs user profiles on JWT authentication (`oidc` profile).
- **Tenant settings** APIs gated by `tenant.settings.read` / `tenant.settings.manage`.
- **Delegation guards** (FR-IAM-006 partial): role permission changes and assignments require acting user to hold target permissions.
- **Tests**: `OidcUserProvisioningIntegrationTest`, `RoleDelegationIntegrationTest`.

## Previously delivered (Phase 3)

- Flyway `V006`, authorization module, organization permission checks, web Auth.js OIDC shell, membership-based tenant access.

## Remaining (Phase 3)

| Item | Status |
|---|---|
| Full-stack OIDC E2E (Keycloak + `oidc` backend + web) | Not verified in CI |
| FR-IAM-004 org subtree / validity periods | Not started |
| Initial `TENANT_ADMIN` bootstrap for first utility admin | Manual / platform process |
| Async tenant context for jobs/events | Backlog |

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (28 tests) |
| Web build | **Passed** (prior run) |

## Next tasks

1. Document and verify local Keycloak + `SPRING_PROFILES_ACTIVE=oidc` + web `AUTH_*` E2E path.
2. Organization-scoped authorization (FR-IAM-004).
3. Platform-scoped permissions for platform operator APIs (optional `platform.tenant.manage` beyond Spring role).
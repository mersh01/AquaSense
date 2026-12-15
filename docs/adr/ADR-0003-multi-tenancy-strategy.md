# ADR-0003: Multi-tenancy database strategy

| | |
|---|---|
| **Status** | Proposed (pending stakeholder confirmation) |
| **Date** | 2026-12-15 |

## Context

`DATABASE_DESIGN.md` and NFR-07 require tenant isolation. Options listed in `ARCHITECTURE.md` §5.2 include shared schema, schema-per-tenant, and database-per-tenant.

## Decision (proposed)

Use **shared PostgreSQL database and shared schema** with:

1. `tenant_id` on all tenant-owned tables (composite FKs where required).
2. **Application-enforced tenant context** on every query and job.
3. **PostgreSQL Row-Level Security** as defense-in-depth with a non-`BYPASSRLS` application role (`aquasense_app`).
4. Transaction-scoped `SET LOCAL` tenant context for RLS policies (implementation Phase 2).

## Alternatives considered

- Schema-per-tenant — higher migration cost; reserve for regulated tenants if required later.
- Database-per-tenant — strongest isolation; not justified for initial national SaaS cost model.

## Consequences

- Requires rigorous pool and async context tests (NFR-04, NFR-07).
- Flyway migrations remain centralized.

## Security implications

RLS never replaces API authorization; both layers are mandatory per `SECURITY.md`.

## Operational implications

Single backup/restore path; noisy-neighbor risk managed via quotas (FR-TEN-005) and NFR-14.

## Related requirements

FR-TEN-003; BR-01; NFR-04; NFR-07.
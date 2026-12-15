# ADR-0004: Monorepo layout

| | |
|---|---|
| **Status** | Accepted |
| **Date** | 2026-12-15 |

## Context

Master implementation prompt proposed an `apps/` + `packages/` + `infrastructure/` layout. Existing repository had documentation only at root.

## Decision

```text
AquaSense/
├── apps/
│   ├── backend/          # Spring Modulith ERP (active)
│   ├── web/                # Next.js admin/operations portal (active)
│   ├── iot-ingestion/      # (future, Phase 6)
│   └── mobile/             # (future, Phase 12)
├── infrastructure/         # Docker, Keycloak, k8s (incremental)
├── docs/
│   ├── adr/
│   ├── implementation/
│   ├── integration/
│   └── operations/
├── scripts/
├── compose.yaml
└── (existing root *.md specifications preserved)
```

Shared npm packages (`packages/ui`, `api-client`) are introduced when a second consumer exists.

## Alternatives considered

- Separate repositories per app — rejected for early phase coordination overhead.

## Consequences

- Single CI workflow can gate backend and web.
- Documentation authority files remain at repository root per README.

## Related requirements

Phase 1 deliverables; NFR-16.
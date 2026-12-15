# ADR-0001: Core system architecture

| | |
|---|---|
| **Status** | Accepted |
| **Date** | 2026-12-15 |

## Context

AquaSense is a national-scale, multi-tenant smart water ERP with IoT ingestion. The documentation in `ARCHITECTURE.md` requires a balance between domain isolation and operational simplicity.

## Decision

Implement the **core ERP as a Spring Modulith modular monolith** (`apps/backend`) with a **separately deployable IoT ingestion service** (`apps/iot-ingestion`, future) when Phase 6 begins.

Inter-module communication uses public module APIs and domain events; no cross-module repository access.

## Alternatives considered

- Early microservices — rejected: unjustified operational cost before proven scale boundaries.
- Single unstructured monolith — rejected: poor long-term boundaries for billing, IoT, and GIS.

## Consequences

- Single primary deployment artifact for ERP initially.
- Spring Modulith verification tests enforce boundaries (NFR-12).
- IoT scale-out remains possible without splitting core financial transactions.

## Security implications

Centralized deployment increases blast radius; compensate with tenant isolation, RLS, and strict authorization (see ADR-0003, `SECURITY.md`).

## Operational implications

Simpler CI/CD and transactions; horizontal scaling via stateless app replicas and read replicas later.

## Related requirements

NFR-12; release gate G1; `ARCHITECTURE.md` sections 4–5.
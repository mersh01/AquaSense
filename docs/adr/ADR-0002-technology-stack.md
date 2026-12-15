# ADR-0002: Technology stack versions

| | |
|---|---|
| **Status** | Accepted |
| **Date** | 2026-12-15 |

## Context

Repository documentation specifies Java 21 LTS, Spring Boot, Spring Modulith, Next.js, PostgreSQL, and Keycloak. Spring Initializr (Dec 2025) defaults to Spring Boot 4.x, which is not yet referenced in project docs.

## Decision

| Layer | Choice |
|---|---|
| Backend runtime | Java 21 |
| Spring Boot | **3.4.1** (parent POM) |
| Spring Modulith | **1.3.1** BOM |
| API docs | springdoc-openapi 2.7.0 |
| Web | Next.js 15.x + React 19 + TypeScript |
| Database | PostgreSQL 16 + PostGIS (Compose image) |
| Migrations | Flyway |

Re-evaluate Spring Boot 4.x only after Spring Modulith compatibility and migration notes are confirmed (see OQ-09).

## Alternatives considered

- Spring Boot 4.2 from Initializr — deferred: major version not approved in `AGENTS.md` / roadmap.

## Consequences

- Aligns with `dev-guide.md` and `AGENTS.md`.
- Dependency renovate/upgrade path stays on Spring Boot 3.4 line.

## Security implications

Stay on supported framework lines with active security patches.

## Operational implications

CI must use JDK 21 (Temurin or Microsoft Build of OpenJDK).

## Related requirements

NFR-16; Phase 1 exit criteria.
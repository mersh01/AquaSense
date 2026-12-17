# Open Questions and Decisions

**Last updated:** 2026-12-17

Items require stakeholder or hardware-team input before **production configuration** of specific vendors/protocols. They do **not** block completing software in the repository (adapters, settings, simulators, and integration hooks stay buildable now; values are wired when stakeholders supply them).

## Development policy (stakeholder agreement)

| Topic | Build now in code | Configure later (after full dev) |
|---|---|---|
| **OQ-01 / OQ-02** (hardware + MQTT) | HTTP/simulator ingest, validation, dedupe, consumption, device registry, credential APIs, configurable broker settings | Protocol fields, EMQX topics, auth secrets, rollover policies per device spec |
| **OQ-07** (payments) | Manual payments, allocations, ledger, reconciliation UI/API, sandbox HMAC callback, provider-agnostic `provider` + reference fields | Live gateway credentials, webhooks, and per-country provider modules |
| **OQ-04 / OQ-06** (tax/subsidy/retention) | Tenant VAT %, tariff tiers, export bundles, audit immutability | Legal retention windows and destruction jobs once legal defines them |

Until configuration day, open questions are tracked as **deferred configuration**, not reasons to stop implementing finishable requirements.

## Open items

| ID | Topic | Question | Impact | Owner |
|---|---|---|---|---|
| OQ-01 | Smart meter hardware | What is the authoritative firmware protocol, payload schema, auth mechanism, and command set? | **Deferred config** for production adapter; simulator + registry + validation continue in dev | Hardware engineering |
| OQ-02 | MQTT vs other transport | Is EMQX/MQTT confirmed for field devices? | **Deferred config** for broker deployment; HTTP ingest path remains primary in tests | Architecture |
| OQ-03 | Tenant commercial model | Is a tenant always one utility, or can national orgs span multiple tenants? | TEN/ORG data model | Product |
| OQ-04 | Tariffs and tax | Approved tariff examples, tax/subsidy/penalty rules for pilot utility? | FR-BIL-009 (subsidies/penalties), billing MVP | Finance stakeholders — **interim:** per-tenant `billingVatRatePercent` implemented; pilot-specific rules still required |
| OQ-05 | Data residency | Required hosting region and cross-border reporting constraints? | Infrastructure, IF-11 | Legal / platform operator |
| OQ-06 | Retention | Legal retention for telemetry, invoices, and audit? | BR-14, data lifecycle | Legal |
| OQ-07 | Payment providers | Which gateways and sandbox credentials for pilot? | **Deferred config** for live gateways; FR-PAY-* software path continues (manual + sandbox HMAC + reconciliation) | Finance |
| OQ-08 | SRS approval | Formal sign-off on draft SRS priorities (M/F/C)? | Release gates G1–G3 | Product owner |
| OQ-09 | Spring Boot baseline | Confirm Spring Boot 3.4.x LTS line vs newer 4.x when Modulith support is verified? | Dependency management | Engineering |

## Documented conflicts

| Documents | Conflict | Proposed resolution |
|---|---|---|
| `spring.io` Initializr vs `AGENTS.md` | Initializr offers Spring Boot 4.2 by default | **ADR-0002** pins Boot 3.4.1 until Modulith and dependencies are verified on Boot 4 |
| `ARCHITECTURE.md` vs `srs.md` | Kafka/EMQX presented as baseline but IF-05 marks MQTT as proposed | Treat messaging stack as **provisional** until OQ-01/OQ-02 close |
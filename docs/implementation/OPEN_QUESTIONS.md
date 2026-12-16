# Open Questions and Decisions

**Last updated:** 2026-12-16

Items require stakeholder or hardware-team input before production implementation.

| ID | Topic | Question | Impact | Owner |
|---|---|---|---|---|
| OQ-01 | Smart meter hardware | What is the authoritative firmware protocol, payload schema, auth mechanism, and command set? | Blocks FR-IOT-* production adapter (Phase 6) | Hardware engineering |
| OQ-02 | MQTT vs other transport | Is EMQX/MQTT confirmed for field devices? | ARCHITECTURE IF-05 | Architecture |
| OQ-03 | Tenant commercial model | Is a tenant always one utility, or can national orgs span multiple tenants? | TEN/ORG data model | Product |
| OQ-04 | Tariffs and tax | Approved tariff examples, tax/subsidy/penalty rules for pilot utility? | FR-BIL-009 (subsidies/penalties), billing MVP | Finance stakeholders — **interim:** per-tenant `billingVatRatePercent` implemented; pilot-specific rules still required |
| OQ-05 | Data residency | Required hosting region and cross-border reporting constraints? | Infrastructure, IF-11 | Legal / platform operator |
| OQ-06 | Retention | Legal retention for telemetry, invoices, and audit? | BR-14, data lifecycle | Legal |
| OQ-07 | Payment providers | Which gateways and sandbox credentials for pilot? | FR-PAY-* | Finance — **interim:** per-tenant HMAC `POST /api/v1/payments/callbacks/sandbox` (`paymentSandboxCallbackSecret`); not a production gateway |
| OQ-08 | SRS approval | Formal sign-off on draft SRS priorities (M/F/C)? | Release gates G1–G3 | Product owner |
| OQ-09 | Spring Boot baseline | Confirm Spring Boot 3.4.x LTS line vs newer 4.x when Modulith support is verified? | Dependency management | Engineering |

## Documented conflicts

| Documents | Conflict | Proposed resolution |
|---|---|---|
| `spring.io` Initializr vs `AGENTS.md` | Initializr offers Spring Boot 4.2 by default | **ADR-0002** pins Boot 3.4.1 until Modulith and dependencies are verified on Boot 4 |
| `ARCHITECTURE.md` vs `srs.md` | Kafka/EMQX presented as baseline but IF-05 marks MQTT as proposed | Treat messaging stack as **provisional** until OQ-01/OQ-02 close |
# Known Issues and Limitations

**Last updated:** 2026-12-15

| ID | Severity | Description | Workaround |
|---|---|---|---|
| KI-01 | Medium | Local agent could not run `./mvnw test` (JDK 17 installed; project requires 21) | Install Microsoft OpenJDK 21; CI uses Java 21 |
| KI-02 | Low | Docker bind-mount for Maven tests failed with "Access is denied" in agent sandbox | Run Maven natively or fix Docker file sharing permissions |
| KI-03 | Low | `next@15.1.3` flagged by npm audit advisory | Plan patch upgrade during Phase 1 hardening |
| KI-04 | Info | Dev Postgres init script embeds default password for `aquasense_app` | Development only; replace for any shared environment |
| KI-05 | Info | Backend uses HTTP Basic placeholder; Keycloak OIDC not integrated | Expected until Phase 3 (FR-IAM-001) |
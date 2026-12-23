# AquaSense Backend

Java 21 + Spring Boot 3.4 modular monolith.

## Commands

```bash
./mvnw test
./mvnw spring-boot:run
```

Requires PostgreSQL (see root `compose.yaml`). Configuration via environment variables documented in `/.env.example`.

Local HTTP Basic users require `SPRING_PROFILES_ACTIVE=dev`. Production uses `prod,oidc` and rejects dev users at startup.
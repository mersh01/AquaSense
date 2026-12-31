# AquaSense Backend

Java 21 + Spring Boot 3.4 modular monolith.

## Commands

```bash
./mvnw test
./mvnw spring-boot:run
```

Requires PostgreSQL (see root `compose.yaml`). Configuration via environment variables documented in `/.env.example`.

Local HTTP Basic users require `SPRING_PROFILES_ACTIVE=dev`. Production uses `prod,oidc` and rejects dev users at startup.

## Translations

`V097` adds tenant languages, tenant translations, and read-only platform packs. Published text is resolved as tenant translation, then platform pack, then English.

- Authenticated: `GET /api/v1/translations?language=en` and `GET /api/v1/translations/languages`
- Public login and registration text: `GET /api/v1/public/translations?language=en`
- Tenant admin (`translation.manage`): `/api/v1/translations/admin/languages`, entries, import, export, and publish. `V098` seeds `public.signIn.welcome` with a `{name}` placeholder.
# Keycloak (local development)

AquaSense uses Keycloak for OIDC authentication in Phase 3+.

## Compose

From the repository root:

```bash
docker compose up -d keycloak
```

Admin console: `http://localhost:8180` (defaults from `.env.example`).

Realm `aquasense` is imported from `realm/aquasense-realm.json` on first start.

## Backend OIDC profile

```bash
export SPRING_PROFILES_ACTIVE=oidc
export AQUASENSE_OIDC_ISSUER_URI=http://localhost:8180/realms/aquasense
```

Replace `change-me-backend-client-secret` in the realm export before any shared environment.
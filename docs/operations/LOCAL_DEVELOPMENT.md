# Local Development

**Last updated:** 2026-12-15

## Prerequisites

| Tool | Version |
|---|---|
| Java | **21** (required for backend) |
| Node.js | 20+ |
| Docker | For PostgreSQL and Redis |
| Git | 2.x |

## 1. Clone and configure

```bash
git clone https://github.com/mersh01/AquaSense.git
cd AquaSense
cp .env.example .env
```

Adjust `.env` if ports conflict. Default app DB password matches `infrastructure/docker/postgres/init/01-roles.sql` (**development only**).

## 2. Start infrastructure

```bash
docker compose up -d postgres redis
```

## 3. Backend

```bash
cd apps/backend
./mvnw spring-boot:run
```

Verify:

- `GET http://localhost:8080/actuator/health`
- `GET http://localhost:8080/api/v1/platform/info`

## 4. Web

```bash
cd apps/web
npm install
npm run dev
```

Open `http://localhost:3000` — the home page displays backend connectivity status.

## 5. Keycloak OIDC (optional)

Start Keycloak with the imported `aquasense` realm:

```bash
docker compose up -d keycloak
```

Backend (JWT resource server):

```bash
cd apps/backend
set SPRING_PROFILES_ACTIVE=oidc
./mvnw spring-boot:run
```

Web (Auth.js — set in `.env`):

- `AUTH_SECRET` — random secret (`openssl rand -base64 32`)
- `AUTH_KEYCLOAK_ID=aquasense-web`
- `AUTH_KEYCLOAK_ISSUER=http://localhost:8180/realms/aquasense`

When `AUTH_KEYCLOAK_ISSUER` is set, `/admin/*` requires sign-in; the BFF forwards the user access token to the backend. Without OIDC env vars, the web app keeps the dev basic-auth BFF (`AQUASENSE_API_USERNAME` / `AQUASENSE_API_PASSWORD`).

**Keycloak roles**

- Create realm role **`PLATFORM_OPERATOR`** and assign it only to national platform operator accounts.
- Utility staff need **tenant membership** in AquaSense (not `PLATFORM_OPERATOR`). A user may hold both roles; tenant APIs require **active membership** on the selected utility.
- The backend maps Keycloak realm roles from JWT `realm_access.roles` to Spring authorities when the `oidc` profile is active (`KeycloakJwtGrantedAuthoritiesConverter`).

**Grant utility access**

Create a user in Keycloak, copy their user **ID**, then as platform operator grant membership via `POST /api/v1/platform/tenants/{tenantId}/memberships` or the web **Grant access** form on `/platform/tenants` with `"initialRoleCode": "TENANT_ADMIN"`.

## 6. Tests

```bash
cd apps/backend && ./mvnw test
cd apps/web && npm run lint && npm run typecheck && npm run build
```

## Troubleshooting

| Issue | Action |
|---|---|
| Flyway validation errors | Ensure Postgres is running and credentials match `.env` |
| JDK version error | Install JDK 21 and set `JAVA_HOME` |
| Web cannot reach API | Set `NEXT_PUBLIC_API_BASE_URL` and check CORS origins in backend `application.yml` |
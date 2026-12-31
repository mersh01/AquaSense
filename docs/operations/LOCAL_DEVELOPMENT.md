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
export SPRING_PROFILES_ACTIVE=dev
./mvnw spring-boot:run
```

On Windows PowerShell: `$env:SPRING_PROFILES_ACTIVE = "dev"`.

The default configuration disables in-memory development users. The `dev` profile restores HTTP Basic `platform` / `tenant-admin` accounts for local work only.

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

## Mobile app

The Flutter client is in `apps/mobile`. It requires HTTPS origins and the `aquasense-mobile` Keycloak client. Setup, role routing, and current limits are in `apps/mobile/README.md`.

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

Web (Auth.js — set in `apps/web/.env.local` or the web process environment):

- `AUTH_SECRET` — random secret (`openssl rand -base64 32`)
- `AUTH_KEYCLOAK_ID=aquasense-web`
- `AUTH_KEYCLOAK_ISSUER=http://localhost:8180/realms/aquasense`
- `AUTH_URL=http://localhost:3000` — canonical public origin for callbacks, secure cookie selection and return from logout
- Leave `AUTH_KEYCLOAK_SECRET` empty for the checked-in public client. Auth.js uses the authorization code flow with S256 PKCE, state, and no client secret. Set a server-only secret only for a separately configured confidential client.

When `AUTH_KEYCLOAK_ISSUER` is set, `/admin/*`, `/platform/*` and `/portal/*` require sign-in. The UI follows this same server setting at runtime; `NEXT_PUBLIC_OIDC_ENABLED` and `NEXT_PUBLIC_AUTH_KEYCLOAK_ISSUER` are no longer needed. The BFF forwards the user's access token or returns 401 without it. Only omit the issuer for local HTTP Basic development. Set `AQUASENSE_ALLOW_BASIC_BACKEND_AUTH=true` together with `AQUASENSE_API_USERNAME` / `AQUASENSE_API_PASSWORD` on the web app (never in production). Do not set these development credentials in OIDC deployments.

Use `http://localhost:3000` for sign-in with the checked-in realm, which only allows that redirect origin. After signing in, select a utility in the header. Ctrl/Cmd+K opens the module finder. Switching tenants clears open forms, filters and drawers.

**Local production-mode check (PowerShell, in `apps/web`)**

Stop any `next dev` or `next start` in this directory before building. They share `.next` with the production build.

```powershell
$env:NODE_ENV = "production"
npm run build
if ($LASTEXITCODE -eq 0) { npm start }
```

1. In a private browser, open `http://localhost:3000/admin/alerts?status=OPEN`. Click **Sign in**, authenticate at the AquaSense realm, and verify the original page and filter return. Use an account with an active membership and permission to read alerts.
2. Check that the authorized tenant loads. A missing or expired access token requires a new sign-in; this build does not store refresh tokens. The session response exposes identity and navigation hints, not bearer tokens.
3. Click **Sign out**. Auth.js clears the app session first, then the browser opens Keycloak's end-session endpoint. **Confirm logout in Keycloak** if prompted. Closing the tab before confirming can leave the SSO session active. The realm must allow `http://localhost:3000/` as a post-logout redirect (the local client inherits its allowed redirects).
4. Reopen the protected page. It should require sign-in, and Keycloak should now ask for authentication. Never share credentials or callback URLs in logs or screenshots.

`next start` here is a production build on local infrastructure, not a public deployment. Use HTTPS, a trusted external origin, matching Keycloak login/logout redirect allowlists and separately managed secrets for deployment.

**Keycloak roles**

- Create realm role **`PLATFORM_OPERATOR`** and assign it only to national platform operator accounts.
- Utility staff need **tenant membership** in AquaSense (not `PLATFORM_OPERATOR`). A user may hold both roles; tenant APIs require **active membership** on the selected utility.
- The backend maps Keycloak realm roles from JWT `realm_access.roles` to Spring authorities when the `oidc` profile is active (`KeycloakJwtGrantedAuthoritiesConverter`).

**Create operators, tenant admins and staff**

The first platform operator still needs the Keycloak realm role `PLATFORM_OPERATOR`. After that, a signed-in operator can add more operators and tenant administrators from `/platform/tenants` with name, phone, email and password. Tenant administrators invite staff from `/admin/staff`; invitees finish setup at `/invite`. People sign in with the phone number. Do not copy Keycloak subject IDs for these flows.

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
| GIS street map is blank | Allow the browser to load map tiles. Default tiles come from OpenStreetMap. Override with `NEXT_PUBLIC_MAP_TILE_URL` and `NEXT_PUBLIC_MAP_TILE_ATTRIBUTION` if you host your own tiles |
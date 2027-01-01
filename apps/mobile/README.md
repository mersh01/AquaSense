# AquaSense mobile

Flutter app for linked customers and assigned field technicians. It uses the existing AquaSense API and Keycloak realm. It does not run its own backend.

## What the app does

After Keycloak sign-in, the app loads the signed-in profile, tenant memberships, and tenant permissions.

- Customers with `portal.account.self.read` see Home, My meters, Support, Bills & payments, Notifications, and Profile.
- Technicians with both `maintenance.workorder.read` and `maintenance.workorder.field` see Dashboard, My tasks, Maintenance, Notifications, and Profile.
- A user who has both sets of permissions chooses a workspace. The backend still authorizes every request.

The app bundles English using the same translation keys as the web catalog. After the API is reachable it downloads published translations and caches them on the device for offline use. Signed-out screens use the public catalog. Signed-in screens use the tenant catalog and the profile language.

Customer screens read linked meters, consumption, invoices, payment records, service requests, and support tickets. A linked customer can update phone, email, and address only when the tenant grants `portal.account.self.contact`. Support tickets can receive a reply and an optional camera photo while the ticket is `OPEN` or `IN_PROGRESS`. Completed field work can be approved or rejected. Rejection requires a reason. Approval does not activate a meter.

Technician screens show only work assigned to the signed-in user. Installation, replacement, reading, and maintenance submissions stay on the server as reviewable field evidence. Drafts and photos are encrypted on the device and are uploaded only when the technician explicitly retries. A lost response is retried with the same operation, and the server remains authoritative.

## Limits that the current backend imposes

- The imported realm has `registrationAllowed` and `resetPasswordAllowed` set to false. **Customer accounts** are created through **Create customer account** on the sign-in screen, which calls `/api/v1/public/onboarding` (SMS verification, then link an existing utility account or apply for a new connection). The tenant must have `customerSelfRegistrationEnabled: true` in general settings (`scripts/build-apk-local.ps1` turns this on for local dev).
- No payment provider checkout is configured. The app shows verified payment records and does not treat a button press as payment.
- Notifications are in-app refreshes of authorized records. There is no push provider.
- Service requests accept a connection, issue type, priority, and description. Address, contact, notes, and optional GPS are written into that description because the request API has no separate attachment fields.
- Customer approval records a decision. Meter activation stays with the authorized ERP processing step, which rechecks stock, device, assignment, and customer ownership.
- Production builds must use HTTPS API and issuer origins with no trailing slash. For Wi‑Fi testing against a laptop, build with `AQUASENSE_ALLOW_HTTP=true` and your PC LAN IP (see below).

## Prerequisites

- Flutter 3.22.2 and Dart 3.4.3, matching this project.
- Android SDK for Android builds. iOS builds require macOS and Xcode.
- A running AquaSense backend on the `oidc` profile, PostgreSQL, and Keycloak with the `aquasense-mobile` public client.
- The mobile user must already exist in Keycloak, have a tenant membership, and be linked to a customer record or assigned field work.

Keycloak imports `aquasense-mobile` only when the realm is created. An already imported local realm does not pick up later realm-file changes; add the same public client in the Keycloak admin console if sign-in reports an unknown client.

The realm client expects:

- Redirect URI: `com.aquasense.mobile:/oauthredirect`
- Post-logout redirect URI: `com.aquasense.mobile:/signedout`
- PKCE method: `S256`

## Run

From `apps/mobile`:

```powershell
flutter pub get
flutter run `
  --dart-define=AQUASENSE_API=https://api.example.com `
  --dart-define=AQUASENSE_ISSUER=https://identity.example.com/realms/aquasense
```

Replace the example hosts with the deployed HTTPS origins. Do not put client secrets in the app. `aquasense-mobile` is a public PKCE client.

## Phone on the same Wi‑Fi (local ERP)

1. Copy `config/local.env.example.json` to `config/local.env.json`.
2. Replace `192.168.1.50` with your PC’s IPv4 on the network the **phone** uses, or leave URLs empty and set the address on the sign-in screen after install (**Save server address**). You can change the IP in **Profile → Change developer PC address** when you join a new Wi‑Fi without rebuilding the APK. The phone must reach ports **8080** (API) and **8180** (Keycloak). Or run `scripts/build-apk-local.ps1` to detect the address and bake a default into the APK.
3. Keycloak must advertise that same host in OIDC metadata (not `localhost`), or the phone cannot complete sign-in. In the repo root `.env`, set `AQUASENSE_KEYCLOAK_HOSTNAME` to that IP and `AQUASENSE_OIDC_ISSUER_URI=http://<IP>:8180/realms/aquasense`, then restart Keycloak and the backend (`docker compose up -d keycloak --force-recreate`). Allow **8080** and **8180** through Windows Firewall on private networks if needed.
4. Build or run with that file (values are baked into the APK at compile time):

```powershell
flutter run --dart-define-from-file=config/local.env.json
flutter build apk --dart-define-from-file=config/local.env.json
```

An APK built without these defines cannot sign in; the Sign in button stays dimmed because no API or issuer URL was embedded.

## Android

```powershell
flutter build apk `
  --dart-define=AQUASENSE_API=https://api.example.com `
  --dart-define=AQUASENSE_ISSUER=https://identity.example.com/realms/aquasense
```

The debug and release manifests register the Keycloak callback scheme and request camera and location only when a screen asks for them. Location is optional on customer requests and required only by the field workflow that records it.

A local debug APK was produced at `build/app/outputs/flutter-apk/app-debug.apk`. That build is not a signed release and was not installed on a device.

## iOS

On macOS:

```bash
flutter build ios \
  --dart-define=AQUASENSE_API=https://api.example.com \
  --dart-define=AQUASENSE_ISSUER=https://identity.example.com/realms/aquasense
```

`ios/Runner/Info.plist` declares the camera and location usage strings and the `com.aquasense.mobile` URL scheme.

## Tests

```powershell
dart analyze
flutter test --no-pub -j 1
```

These tests use fixtures. They do not sign in to a live Keycloak realm or prove a device build.

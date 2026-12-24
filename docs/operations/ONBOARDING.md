# Onboarding (phone, SMS, self-registration)

**Last updated:** 2026-12-24

## Overview

End users never use the Keycloak admin console. Keycloak remains the only password store; AquaSense provisions users through the **Keycloak Admin API** (`aquasense-provisioning` service account) and public onboarding APIs.

## Configuration

| Property | Purpose |
|---|---|
| `aquasense.onboarding.sms.provider` | `fake` in dev/test (logs dispatch only, never message body). **Production refuses to start with `fake`.** |
| `aquasense.onboarding.keycloak.admin.enabled` | Set `true` when `RestKeycloakUserProvisioner` should call Keycloak (requires client secret). |
| `AQUASENSE_KEYCLOAK_PROVISIONING_SECRET` | Secret for `aquasense-provisioning` confidential client |

Tenant opt-in: `general` settings JSON `customerSelfRegistrationEnabled: true`.

## Public APIs

Base path: `/api/v1/public/onboarding`

- `GET /utilities` — tenants open for customer self-registration
- Customer register: `register/start`, `register/verify-phone`, `register/complete`
- Customer link: `link/start`, `link/complete` (account number + SMS to phone on customer record)
- Connection application: `connection-application` (pending staff approval)
- Password reset: `password-reset/start`, `password-reset/complete` (terminates Keycloak sessions)

Responses do not reveal whether a phone or account exists.

## SMS provider

Production requires a real `SmsSender` implementation. **Provider not selected yet** — configure once you choose the vendor.

## Staff invitations

Permissions: `identity.staff.invite`, `identity.staff.manage` (on `TENANT_ADMIN`). Schema: `staff_invitations`. Tenant-scoped staff invite HTTP APIs are the next slice on this branch (DB + permissions included).
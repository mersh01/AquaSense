# Onboarding (phone, SMS, self-registration)

**Last updated:** 2026-12-28

## Overview

End users never use the Keycloak admin console. Keycloak remains the only password store; AquaSense provisions users through the **Keycloak Admin API** (`aquasense-provisioning` service account) and public onboarding APIs.

## Configuration

| Property | Purpose |
|---|---|
| `aquasense.onboarding.sms.provider` | `fake` in dev/test (logs dispatch only, never message body). **Production refuses to start with `fake`.** |
| `aquasense.onboarding.keycloak.admin.enabled` | Set `true` when `RestKeycloakUserProvisioner` should call Keycloak (requires client secret). |
| `AQUASENSE_KEYCLOAK_PROVISIONING_SECRET` | Secret for `aquasense-provisioning` confidential client |

Tenant opt-in: `general` settings JSON `customerSelfRegistrationEnabled: true`. New tenants default to `false`. Existing tenants that received the V085 backfill keep `true` until an administrator changes the setting. Public utility listing and registration bind the tenant for PostgreSQL row-level security before reading `tenant_settings`.

## Public APIs

Base path: `/api/v1/public/onboarding`

- `GET /utilities` — tenants open for customer self-registration
- Customer register: `register/start`, `register/verify-phone`, `register/complete`
- Customer link: `link/start`, `link/complete` (account number + SMS to phone on customer record)
- Connection application: `connection-application` (pending staff approval)

Staff review (`X-Tenant-ID` + `customer.registration.review`):

- `GET /api/v1/connection-registration-applications` — optional `status` filter, newest 200
- `POST /api/v1/connection-registration-applications/{id}/approve` — body `{ "customerId": "…" }`; grants `CUSTOMER_PORTAL` membership if needed and links the applicant to that customer
- `POST /api/v1/connection-registration-applications/{id}/reject`
- Password reset: `password-reset/start`, `password-reset/complete` (terminates Keycloak sessions)

Responses do not reveal whether a phone or account exists.

## SMS provider

Production requires a real `SmsSender` implementation. **Provider not selected yet** — configure once you choose the vendor.

## Staff invitations

Permissions: `identity.staff.invite`, `identity.staff.manage` (granted to `TENANT_ADMIN`). The inviter must already hold every permission on the selected role. Existing tenants receive the default material-request permissions for `TENANT_ADMIN` and `TENANT_MEMBER` through Flyway `V090`.

**Tenant APIs** (`X-Tenant-ID` + auth):

- `GET /api/v1/staff-invitations`
- `POST /api/v1/staff-invitations` — SMS contains invite link `{link-base-url}?tenantId=…&token=…`
- `POST /api/v1/staff-invitations/{id}/resend`
- `POST /api/v1/staff-invitations/{id}/revoke`

**Public accept** (`/api/v1/public/onboarding/staff-invite/*` and web `/invite`): preview → SMS OTP → password → tenant membership + role assignment.

Platform operators create additional operators with `POST /api/v1/platform/operators` and tenant administrators with `POST /api/v1/platform/tenants/{tenantId}/administrators`. Both accept phone, email, full name and password and provision the Keycloak user through the Admin API.

User email is unique across AquaSense accounts when present. Comparison is case-insensitive. Platform create APIs return `409` when the email is already registered. Public registration and staff-invite acceptance keep the generic rejection response.

Config: `aquasense.onboarding.staff-invite.link-base-url` / `AQUASENSE_STAFF_INVITE_LINK_BASE_URL`.
# Customer mobile workspace

`CustomerPage(tab: …)` provides the home (0), meters (1), support (2), bills (3)
and updates (4) bodies. `CustomerContactPanel` belongs inside Profile. The shell
owns authentication, the selected utility, navigation and session changes.
Customer data is held in memory only. A network connection is required.

## Access

Use a Keycloak bearer token, `X-Tenant-ID`, and
`Accept: application/vnd.aquasense.decimal+json, application/json;q=0.9`.
The backend verifies tenant access and permissions. The signed-in AquaSense
user needs an active customer user link in that tenant. Neither the mobile app
nor the new routes choose a customer by a client-supplied customer ID. The
portal role already supplies the self-service permissions; it does not supply
general customer editing rights. Contact editing is an opt-in self-service grant.

All paths below are relative to `/api/v1/`. The new read APIs return HTTP 200.
Lists use `page` (zero-based) and `size` (default 20, clamped to 1–50), with
`content`, `page`, `size`, `totalElements` and `totalPages`. Missing access or
link returns 403. A connection outside the linked account is not disclosed by
the usage route (404).

## Account and meters

- `GET me/portal/account` (`portal.account.self.read`) supplies the customer,
  utility accounts and connection selector. The existing selector and service
  request history are bounded to the first 200 connections.
- `GET me/portal/meters` (`portal.account.self.read`) pages **connections**,
  sorted by connection number then ID. Each row has `connection` (ID, number,
  status, service address and optional coordinates) and nullable `meter`. An
  empty installation means a connection is eligible for viewing without
  inventing a meter. The meter includes the device and installation IDs, serial,
  external ID, manufacturer, model, status, installation status and time.
  Installation coordinates are suppressed for devices previously attached to
  another connection because the coordinates belong to the device. No operator
  notes or device credentials are returned.
- `GET me/portal/meters/{connectionId}/usage?days=30` additionally requires
  `portal.consumption.self.read`. `days` is 1–365. The response contains
  `installationId`, `latest` (nullable register value, unit and timestamp),
  and `consumption` (the existing telemetry totals DTO). Latest reads require
  the active installation and an eligible reading status. The server limits
  the measurement window to the current ownership period and installation,
  and uses its existing device totals logic for billable and excluded volume.
  The latest reading can predate the selected window. A missing current ownership
  period or installation returns 404. No client-side usage calculation is made.
- `PATCH me/portal/account/contact` requires **both** `portal.account.self.read`
  and `portal.account.self.contact` (V075). Provision the latter only for approved
  self-service roles. No `customer.update` authority is necessary. Without the
  self-edit grant the customer's contact panel is read-only.
  Send only changed values: `phone` (6–15 digits with common separators, up to
  30 characters), `email` (valid email, up to 255), `address` (single line,
  up to 2,000). Supply at least one nonblank field. Omitted/null values are
  unchanged. Invalid input returns 400. Success returns 204 and records a
  tenant audit event with actor, target and supplied field flags, not submitted
  contact values. This does not edit Keycloak, the customer name, service address
  or status.

## Bills, payments and updates

`portal.invoice.self.read` permits `GET me/portal/invoices`,
`GET me/portal/invoices/{id}` and `GET me/portal/payments`. Monetary values
are displayed as provided by the server. Transaction history is newest recorded
first, with ID, provider, reference, original amount, currency, status and
received/verified/created timestamps. A payment detail shows the selected list
record; refresh the list for current status. No downloadable receipt, approved
checkout provider or payment initiation endpoint is available to this client.
The app never submits a payment or marks a bill paid.

Pull down to refresh a tab. Updates polls the visible pages of authorized
requests, tickets, invoices and payments every minute while foregrounded and
refreshes on resume. These are current statuses grouped by source, not a
chronological change log, push notifications or an unread-message store.

## Support

- `GET`/`POST me/support/tickets` and `GET me/support/tickets/{id}` use
  `support.ticket.self.read` / `.create`. Send the linked `serviceConnectionId`,
  `category` (`SERVICE`, `BILLING`, `TECHNICAL`, `OTHER`), `subject`,
  `description` and `priority`.
- `GET`/`POST me/portal/service-requests` and `GET me/portal/service-requests/{id}`
  use `portal.request.self.read` / `.create`. Submit a linked
  `serviceConnectionId`, `priority`, `issueType` and `description`. The issue
  choices include `METER_INSTALLATION`, `METER_REPLACEMENT`, `METER_READING`
  and `MAINTENANCE`. A new installation still requires an existing service
  connection. The description includes service address, contact, notes and,
  only on explicit selection, GPS coordinates. Location denial does not block
  submission. Coordinates can be removed before confirming; they are not
  written to the connection or device. Request detail includes linked work
  status and schedule when available.
- The existing maintenance history is connection-scoped, not private messaging.
  Anyone with access to that record can see the description; review access
  after account transfers before deploying with sensitive location/contact
  data. Submissions require confirmation, block duplicate taps and are never
  automatically replayed. After a timeout, check history before resubmitting.

## Verification

Run `flutter test test/customer_test.dart` from `apps/mobile` and
`./mvnw -Dtest=CustomerPortalMobileIntegrationTest,CustomerPortalIntegrationTest,CustomerPortalRoleBootstrapIntegrationTest test`
from `apps/backend` (quote the `-Dtest=…` argument in PowerShell).
Exercise real device permission denial, GPS capture/removal, utility switching
and sign-out separately with a linked test identity.

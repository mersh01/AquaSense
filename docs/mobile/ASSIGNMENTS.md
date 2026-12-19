# Assigned technician work orders

Use a Keycloak bearer token and `X-Tenant-ID: <uuid>` on every request. The server resolves the
AquaSense user from the signed-in identity and checks membership in the selected active tenant.
The caller cannot supply the assignee, organization, tenant or resulting status.

## Provisioning and dispatch

Both `maintenance.workorder.read` and `maintenance.workorder.field` are required on **all three**
routes. The caller must have current permission scope over the work order's active organization
unit, and `assignedTo` must equal the current AquaSense user ID. Membership, scope and ownership
are rechecked at sync, including retries. Being a manager does not substitute for field access.

V072 registers `maintenance.workorder.field` without granting it to any role, including
administrators. Provision the first grant explicitly through the deployment's authorized role
provisioning process: the existing role editor cannot delegate a permission the operator does not
hold. Do not give technicians `maintenance.workorder.manage` or `organization.manage` for this
workflow. Uploading new photos via `POST /api/v1/files` requires `file.upload` separately.

Dispatchers continue to assign existing work through the ERP (`PATCH /api/v1/maintenance/work-orders/{id}/assignment`).
An assignment alone does not grant field access. A change of assignee clears acceptance.
For users with field permission but without work-order management, the ERP work-order list,
detail, history and evidence reads also enforce assignment. No self-assignment operation is provided.

## Read

`GET /api/v1/me/work-orders?page=0&size=20&status=ASSIGNED` returns HTTP 200. Page is zero-based;
size is 1–100. Omit `status` for all states. Accepted filters are `SCHEDULED`, `ASSIGNED`,
`IN_PROGRESS`, `COMPLETED` and `CANCELLED`. Order is `updatedAt` descending, then `id` ascending.
Totals reflect the filter; `summary` counts **all** visible assignments before the status filter.

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0,
  "summary": {"SCHEDULED": 0, "ASSIGNED": 0, "IN_PROGRESS": 0, "COMPLETED": 0, "CANCELLED": 0}
}
```

`GET /api/v1/me/work-orders/{id}` returns HTTP 200 with the same flat object as each `content`
entry and a successful action. IDs are UUIDs. Timestamps are UTC ISO 8601 instants. Keep the
original `updatedAt` string, including microseconds, for the next write.

```json
{
  "id": "68ab8ac5-bc7c-4b51-9f07-3e5cb941cf68",
  "status": "ASSIGNED",
  "updatedAt": "2026-12-19T10:32:41.123456Z",
  "assignedTo": "ba10b612-2c85-4638-82e7-45f474d61310",
  "notes": null,
  "siteLatitude": null,
  "siteLongitude": null,
  "scheduledAt": null,
  "maintenanceRequestId": "5ccc6963-93cb-4e56-8754-7dfca4403bd4",
  "issueType": "LEAK",
  "description": "Inspect supply line",
  "priority": "HIGH",
  "serviceConnectionId": "64b501ab-d0f7-4146-8aac-ed64d4d3a61d",
  "address": "12 West St",
  "acceptedAt": null,
  "organizationUnitId": "660df39b-cad3-4917-a2de-985e4580c836",
  "deviceId": null,
  "completedAt": null
}
```

`notes`, coordinates, schedule, service connection, address, device, acceptance and completion
may be null. Address is the linked service address, not a customer profile address. It is
returned only when the connection matches the assignment's unit and is available in the customer
module's bounded connection lookup (currently the first 200 connections per customer).

## Submit or replay

`POST /api/v1/me/work-orders/{id}/actions` with `Content-Type: application/json`:

```json
{
  "operationId": "bd87e995-acb2-445b-bd9d-6b3d61e476c1",
  "expectedUpdatedAt": "2026-12-19T10:32:41.123456Z",
  "action": "NOTE",
  "notes": "Leak located at shutoff valve",
  "latitude": 9.01234,
  "longitude": 38.73217,
  "accuracyMeters": 8.5,
  "photoUris": ["aquasense-file://27ab4aed-6879-4019-a488-151336b8a296"]
}
```

`operationId` (UUID), `expectedUpdatedAt` (instant) and `action` are required.

- `ACCEPT`: once while `ASSIGNED`; sets `acceptedAt` without introducing an ERP status.
- `START`: accepted `ASSIGNED` → `IN_PROGRESS`.
- `NOTE`: nonblank notes while `ASSIGNED` or `IN_PROGRESS`; no status change.
- `COMPLETE`: `IN_PROGRESS` → `COMPLETED`, except `METER_INSTALLATION`, `METER_REPLACEMENT`
  and `METER_READING`. Those tasks require the specialized fieldwork workflow.

Optional notes are limited to 2,000 characters. Nonblank notes update the work-order notes and
are retained in history and evidence. Submit both latitude (−90…90) and longitude (−180…180)
or neither. Optional accuracy requires a coordinate pair and is 0…99,999,999.99 metres.
The site location is updated as GPS, rounded to seven decimal places (accuracy to two).
Pass at most ten `aquasense-file://<uuid>` image references uploaded by this user in this tenant.
External URLs, local paths and another user's uploads are not accepted.

Each success returns HTTP 200 with the updated detail. Web assignment, status and site changes
and field actions lock the same order. A new operation checks the exact revision, writes history,
evidence and a replay receipt atomically, and advances `updatedAt`, even for identical notes.
Keep one immutable operation ID and payload across transport retries. After current authorization
checks a matching retry returns the original detail, which can predate later changes. Fetch again
to reconcile. Receipts are scoped to tenant and user, bind the order and request hash, and are
retained with work history (no automatic expiry).

- `400`: malformed request, invalid pagination/filter, missing fields, invalid coordinates or photo URI.
- `401`/`403`: authentication, membership, permission or organization access unavailable.
- `404`: missing or no longer assigned order, or a missing/unowned photo.
- `409`: stale revision, invalid transition, specialized completion required, or reuse of an
  operation ID for different work. Refresh and review before issuing a **new** operation; never
  silently replace `expectedUpdatedAt` on a queued command.

## Fieldwork module

`maintenance.api.AssignedWorkApi` runs inside the caller's write transaction.
`requireAssigned(id, expectedUpdatedAt)` locks and reauthorizes an `IN_PROGRESS` assignment;
null skips only the revision comparison. `Task` contains `id`, `serviceConnectionId`,
`organizationUnitId`, `assignedTo`, `issueType` and `updatedAt`. After applying the specialized
operation in that transaction, `completeAssigned(id, notes)` rechecks assignment and status and
uses the normal ERP completion history and preventive-schedule handling.

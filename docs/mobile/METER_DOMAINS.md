# Field meter domain integration

The `fieldwork` application service owns assignment, customer consent, administrator review,
replay protection and the outer transaction. The following Spring Modulith APIs join that
transaction and use the authenticated tenant context. They are not mobile REST endpoints.
Do not let a client choose the tenant, organization, uploader, or device to activate.

## Prepare serialized stock

1. Register a device and receive one serial-tracked inventory unit in the same tenant. The two
   serial numbers must match exactly, including case. Use an active item and an active stock
   location **in the work order's organization unit**.
2. `POST /api/v1/inventory/serials/{unitId}/link-device?issue=false` with
   `{"deviceId":"<registered-device-uuid>"}` links the device and records `linkedAt` without
   moving stock. The response remains `IN_STOCK` with a location. This opt-in mode is needed
   because the original route (no `issue` parameter, or `issue=true`) immediately issues the
   unit, clears its location and sets its inventory status to `INSTALLED`. Already issued units
   are not candidates; this change does not reverse existing stock movements.
3. `FieldStockApi.available(organizationUnitId, query, limit)` returns up to 100
   `Meter(unitId, deviceId, serialNumber, model)` records; the fieldwork endpoint requests 30.
   Search is a case-insensitive literal serial substring, with exact matches first. Only linked,
   in-stock units with positive whole-unit availability, active serial items and active locations
   qualify. The device registry must agree on tenant, ID and serial. Only `REGISTERED` or
   `PROVISIONED` devices without an active installation qualify.

## Submit and process

- `FieldInstallationApi.activeDevice(connectionId)` returns the active installation's device ID
  or `null` for an authorized connection with none. `validateAvailable(deviceId, serialNumber)`
  checks eligibility without issuing, reserving or activating a meter. Technician submission and
  customer acceptance of installations/replacements do not change stock or activate devices.
- Only during administrator processing of an approved review, `FieldStockApi.claim(org, unitId,
  serialNumber)` locks the tenant serial, checks the exact location organization, link and serial,
  then uses the existing serialized issue service. It locks and decrements the balance by one
  and writes an `ISSUE` movement with reference `FIELD-CLAIM` and the performing user. Inventory
  status `INSTALLED` means issued, not device activation. A repeated claim fails.
- `FieldInstallationApi.install(connectionId, deviceId, serialNumber, expectedOldDeviceId, notes,
  latitude, longitude, accuracyMeters)` locks the connection and candidate device, rechecks
  eligibility and locks the active installation. A null old ID requires no active meter; otherwise
  it must match exactly. Removal preserves the old installation and notes. The existing installer
  activates the new device; the location service stores GPS and publishes the normal GIS event.
  Removal retains the standard registry behavior: the old installation becomes `REMOVED`, but the
  old device is not automatically decommissioned or returned to stock. Failures roll back the
  transaction, including any preceding claim and readings.
- `FieldReadingApi.submit(deviceId, reading, measuredAt, photoUri, notes, latitude, longitude)`
  requires an installed meter. Use the old meter **before** removal and the new meter **after**
  installation. The manual reading service records `m3`, the uploaded `aquasense-file://` URI,
  GPS in the evidence notes and the current actor. This is the technician for a reading task
  and the processing administrator for installation/replacement readings. It returns `APPROVED`
  or `PENDING` according to `manualReadingsRequireApproval`. Pending readings are not validated;
  a different reviewer must approve or reject them. Customer acceptance is not reading approval.
- `FieldPhotoApi.requireOwned(fileId, userId)` checks the tenant, uploader and upload image
  allowlist (JPEG, PNG, WebP). The caller passes the server-resolved technician ID. `open(fileId)`
  streams a tenant image as a one-shot Spring `Resource`. Only use it after authorizing the
  specific review and selecting the file ID from that review's stored photo IDs. Never expose it
  as an arbitrary file-ID download. The review route does not grant generic `file.read`.

## Provisioning

Use scoped assignments and the existing tenant membership checks. No new grants or schema
changes are made by these adapters.

- **Store operator:** `inventory.serial.manage`, `device.read`, `organization.read` and
  `organization.manage` at the stock location for prelinking. Registering the device additionally
  requires `device.create`.
- **Assigned technician:** `maintenance.workorder.field`, `maintenance.workorder.read`,
  `organization.read`, `device.read` and `file.upload`; also `inventory.serial.read` for
  installation/replacement selection and `telemetry.manual.submit` for reading tasks.
  Do not grant installation, stock issue or organization management to submit work.
- **Customer:** linked current owner with `portal.request.self.read` and, for a decision,
  `portal.request.self.create`. Photo access is limited to the authorized review.
- **Processing administrator:** `maintenance.workorder.manage`, `organization.read`,
  `organization.manage`, `inventory.serial.manage`, `inventory.movement.manage`, `device.read`,
  `device.install`, `device.update` and `telemetry.manual.submit`. The processor must not be the
  technician or the customer decision maker. No hardcoded role name is used for this decision.
  `gis.asset.manage` is optional: without it, GPS is stored but automatic GIS asset sync is skipped.
- **Manual reading reviewer:** `telemetry.read` to list submissions, `telemetry.manual.approve`
  for decisions, and `file.read` if using the generic file download rather than a review route.

Check effective grants explicitly. In particular, the baseline tenant administrator permission
list does not include the two `telemetry.manual.*` permissions, and field access is not granted
by membership alone. Provision missing initial permissions through the deployment's authorized
role provisioning process; an operator cannot delegate a permission they do not hold. See
[assigned work orders](ASSIGNMENTS.md) for dispatch and field eligibility.

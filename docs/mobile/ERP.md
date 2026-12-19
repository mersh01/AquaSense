# Reviewing mobile fieldwork in the ERP

Open **Maintenance → Work orders** and select a work order. The detail page requires `maintenance.workorder.read`. The **Mobile field review** panel also requires `maintenance.workorder.manage` in the selected tenant. It does not use the development permission fallback. Spring enforces permissions, tenant membership, organizational scope and submission state on each request.

The panel shows the latest submission, including the decision, field notes, meter details, measurements and reading status when provided. Select **View photo** to fetch an individual image. Closing the preview, changing submissions or leaving the page releases the browser object URL. A missing submission hides the panel; other load errors offer a retry.

Before dispatch, open the registered device and choose **Prepare for field work** on its matching serialized stock unit. This calls `link-device?issue=false`, leaving the unit `IN_STOCK` in its active organization location. The older **Link to device** action issues stock immediately and is not field preparation.

Only `APPROVED` submissions offer **Process submission**. For `METER_INSTALLATION` or `METER_REPLACEMENT`, the manager also needs `device.install`, `device.update`, `inventory.movement.manage`, `inventory.serial.manage` and `telemetry.manual.submit`. Confirming processes the specific submission. The panel does not approve, reject or directly change work-order status. A processed submission does not imply its reading is approved.

## API behavior

The web client uses the authenticated `/api/backend` proxy with `X-Tenant-ID`. Relative to `/api/v1/maintenance/work-orders/{workOrderId}/field-review`:

- `GET` returns the latest review or `404` if absent.
- `GET /{id}/photos/{index}` returns binary evidence. Indexes start at zero; the UI numbers photos from one.
- `POST /{id}/process` has no body. The returned review replaces the cached review. On failure the client reloads the current review instead of automatically retrying the action. It refreshes tenant-specific maintenance data and, for meter changes, the associated device, installation, inventory, telemetry and consumption caches.

## Verification

From `apps/web`, run `npm test -- src/app/admin/maintenance`, `npm run typecheck` and `npm run lint`. These tests substitute HTTP responses; they do not validate live authentication, browser image decoding or server-side processing. For a signed-in check, use a test tenant and approved test work order, inspect the evidence, cancel once, then confirm and verify the resulting work order and reading status after reload.

# Technician field workflow

`features/field/field.dart` exports `FieldPage(tab: ...)` for the signed-in
technician shell and `clearFieldData(userId, tenantId)` for logout. Riverpod
binds the repository to the current session and utility. GoRouter owns shell
navigation; an order opens on a pushed Material route. Requests use the shared
tenant-scoped `AquaApi`. See [dispatch and assignment permissions](ASSIGNMENTS.md)
and [meter provisioning and processing](METER_DOMAINS.md).

## Using the app

- **Dashboard (0):** server counts across authorized assignments, recent orders
  and a shortcut to drafts on this device. **My tasks (1):** filter by work
  status or local drafts. Lists request 20 records at a time.
- **Maintenance (2):** starts with in-progress orders. Accept an assigned job
  before starting it. Check the scheduled time, priority, location, description
  and references. Opening directions asks before sharing the site with a maps app.
  Inspection notes, GPS and camera evidence can accompany an action.
- **Notifications (3):** in-app feed of the latest status and update time for
  each authorized assignment. Pull down to refresh. It is not push delivery,
  an unread counter or a complete event log.

Ordinary repairs may be completed directly or submitted for customer review
when linked to a connection. Installation, replacement and manual reading use
the specialized submission only. Confirm the service address; if missing or
wrong, contact dispatch. Capture GPS, notes and 1–8 JPEG photos. The camera
and foreground location permissions are requested on use. Meter lookup
requires connectivity; select a unit online before going offline or finish
the selection on return. Confirm the physical serial exactly. Enter readings
in m³ as decimal strings (up to 14 integer and 6 fractional digits). Replacement
also needs the removed meter's final reading and the replacement reason.
Measurement time is captured on reading entry, not regenerated on retry.

The server resolves the connection and existing meter. The phone never issues
stock, activates a device, approves a reading or processes a review. Open the
order for the current review status and rejection reason. Only `REJECTED`
allows a new submission after a review exists. A pending or approved submission
is not a completed installation.

## Offline storage and recovery

Load assignments before leaving coverage. Offline access requires the shell's
valid scoped session. A network failure can fall back to the encrypted cache;
an HTTP error cannot. The local list covers cached orders, not all assignments.
The cache keeps up to 100 recent non-draft orders on list refresh plus accessible
drafts. A single draft per order stores notes, location, meter fields, photo IDs,
the operation UUID and the original `updatedAt` string. Edits save after a short
pause or on backgrounding. Use **Save draft** and check the saved indicator
before closing the app. The drafts filter never sends work.

The app support directory contains a private namespace per user/tenant pair,
an authenticated encrypted index and separate encrypted photo files. AES-256-GCM
uses a fresh nonce per write and binds ciphertext to the namespace and filename.
The random key is stored separately through `flutter_secure_storage`. File
replacement uses a flushed encrypted temporary file. The index also retains
the last 50 acknowledged operations locally. Explicit logout must await
`clearFieldData` for each relevant utility; this invalidates old storage handles
and deletes the key and files, **including unsent drafts**.

1. Send or retry only after reviewing the order and confirming. The app freezes
   the payload, fetches the current assignment and review, then uploads each
   photo and saves its acknowledged URI before continuing.
2. `POST me/work-orders/{id}/actions` carries the original UUID and revision.
   On a lost response, explicitly retry the identical request to recover the
   server receipt. A new revision is never substituted automatically.
   `POST me/field-work/{id}/submit` also preserves measurement time and exact
   readings. If the review is already recorded, check its status instead of
   resending. Discard a superseded local copy only after checking the result.
3. On a conflict, refresh, compare the current order and draft, then explicitly
   revise or discard. Revising creates a new operation and requires confirmation
   of the address and meter again. A denied or missing order is removed from
   accessible cache; encrypted drafts remain quarantined until authorized again
   or erased at logout. A 404 on the review lookup means no visible review,
   not permission to bypass assignment checks.

## Verification and limits

From `apps/mobile`, run `flutter test test/field_test.dart test/field_widget_test.dart`
and `flutter analyze`. Tests cover authorization loss, offline restart, cross-scope
isolation, tampering, logout, retries, revisions, review gating, evidence validation
and confirmation UI. On Android and iOS separately verify camera format, location
denial, map launch, interrupted upload, restart offline, reassignment and logout.
These device checks are not covered by mock storage or widget tests.

The camera plugin may stage temporary media before returning control. The app
deletes the returned camera file after reading; native camera copies or an OS
kill during capture are outside that guarantee. Only saved photos are recoverable.
If upload succeeds but its response is lost, retry can create an unreferenced
server file because the file endpoint has no receipt key. The work operation
remains idempotent. Background synchronization, push delivery and automatic
conflict merging are intentionally absent.

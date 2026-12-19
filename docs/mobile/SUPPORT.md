# Customer ticket conversation

Ticket details in the customer app include a public conversation. Creation still
uses `POST me/support/tickets` without a photo. Follow-up replies may attach one
camera JPEG.

## Access

Use the existing Keycloak bearer token and `X-Tenant-ID`. The linked customer
may read and reply only on their own tickets. Staff use the tenant ticket APIs
with organization-scoped `support.ticket.read` / `support.ticket.manage`.
Customers are not granted `file.upload` or `file.read`. Photo bytes are served
only through the ticket message route after the ticket is authorized.

Internal status notes stay on `GET /api/v1/support/tickets/{id}/status-history`.
They are not copied into the conversation.

## Customer routes

All paths are relative to `/api/v1/`.

- `GET me/support/tickets/{id}/messages?page=0&size=20` (`support.ticket.self.read`)
  returns newest-first public messages: `id`, `authorType` (`CUSTOMER` or
  `STAFF`), `body`, `hasPhoto`, `createdAt`. `size` is clamped to 1–50.
- `POST me/support/tickets/{id}/messages` requires both
  `support.ticket.self.read` and `support.ticket.self.create`. Send multipart
  `operationId`, `body` (1–2000 characters) and optional `photo`. Replies are
  accepted only while the ticket is `OPEN` or `IN_PROGRESS`. The same
  `operationId` with the same body and photo returns the original message.
  A reused `operationId` with different content returns 409.
- `GET me/support/tickets/{id}/messages/{messageId}/photo`
  (`support.ticket.self.read`) returns the image for that message.

Staff equivalents live under `/api/v1/support/tickets/{id}/messages`. A staff
reply records the first-response timestamp when it was still empty. Resolved
and closed tickets reject new replies; reopen the ticket through the existing
lifecycle before continuing the conversation.

Photos use the existing validated image upload (JPEG, PNG or WebP, 10 MB).
The mobile client captures a JPEG with the camera and submits multipart through
the existing Dio client. Downloads use the authorized ticket photo GET.

## App behaviour

`TicketThread` loads inside ticket details. Confirm before send. Duplicate taps
are blocked. After a timeout, refresh the conversation before retrying with the
same `operationId`. Camera denial does not block a text reply.

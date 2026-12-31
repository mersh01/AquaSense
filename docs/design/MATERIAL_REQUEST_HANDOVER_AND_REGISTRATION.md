# Material request, handover, and customer registration

**Status:** Approved — governance rules enforced (scoped visibility, request-only warehouse issue, registration after field process); charging/mobile offline pending  
**Date:** 2026-12-24  
**Authority:** Product / operations requirements; implements traceability goals in `AGENTS.md` (audit, tenant isolation, financial integrity where charging applies).

## Goal

Every item must be traceable from the store to its final place. At any moment the system answers: who asked for it, who approved it, which store it left, who holds it, which job used it, which customer it belongs to, and what happened afterwards. The same rules apply to every kind of work.

## Current system vs target

| Area | Today | Target |
|------|--------|--------|
| Stock | Receipt, issue, transfer, adjustment; `performedBy` on movements | Recipient and **holder** (custody locations) |
| Requests | Maintenance **work** requests only | **Material requests** with approval |
| Parts used | Work order evidence; stock drops **directly from store** | Use from **technician holding**; store not deducted twice |
| Meters | Submit → customer approve → manager **process** → then store issue + install | **Hand to technician first**; install consumes holding |
| Transfers | Quantity items only | **Serial-numbered** unit transfers (custody / store ↔ holder) |
| Customer registration | Meter install on connection after field process; parts not on customer approval UI | **`customer_materials`** after approve + finalize; charges on invoice |

Existing building blocks to extend (do not replace blindly):

- `inventory` module: locations, balances, movements, serial units, `FieldStockApi.claim`.
- `maintenance`: work orders, `assignedTo`, work order evidence / `work_order_parts_used`.
- `fieldwork`: `field_work_reviews`, customer approve, manager process.
- `billing`: invoice lines (for chargeable materials).

## Roles

| Role | Responsibility |
|------|----------------|
| Requester | Technician, admin, or other permitted user who asks for material **for themselves** |
| Approver | Supervisor who accepts, reduces, or rejects the request |
| Storekeeper | Prepares and hands over material |
| Recipient | Confirms receipt; responsible until use, return, or accepted custody transfer |
| Customer | Approves or rejects work at their connection (customer-purpose jobs) |
| Manager | Finalizes work; resolves disputes; may override unavailable customer |

**Separation of duties:** every request approved; nobody approves own request; storekeeper ≠ recipient; nobody, including an administrator, may request material for another person. After receipt, a holder may transfer custody to another member; stock stays reserved with the sender until the recipient accepts.

## Flow (eight steps)

| Step | Who | What happens | Stock effect |
|------|-----|----------------|--------------|
| 1. Request | Requester | Items, quantities, purpose; recipient is always the requester | None |
| 2. Approve | Approver | Approve all, part, or reject with reason | **Quantity reserved** |
| 3. Hand over | Storekeeper | Pick and scan serials | None until confirmed; stays reserved |
| 4. Receive | Recipient | Confirm what arrived (app) | **Store → recipient custody** |
| 5. Use | Technician | Record use on work order | Marked **pending use** (not yet customer-registered) |
| 6. Accept | Customer or supervisor | Approve or reject work | None yet |
| 7. Finalize | Manager | Process approved work | Leaves holder; **registered to destination** |
| 8. Return | Current holder | Unused items returned | **Holder → store** |
| 9. Transfer | Current holder | Send held items to another member | Reserved with sender until accept |
| 10. Accept transfer | Designated recipient | Accept or reject | **Sender custody → recipient custody** on accept |

**Dispute at receive:** only confirmed quantity moves; difference stays reserved until storekeeper resolves.

### Request statuses

`SUBMITTED` → `APPROVED` | `REJECTED` → `HANDED_OVER` → `RECEIVED` → `CLOSED`

Also: `CANCELLED` (before handover), `PARTIALLY_RECEIVED`. Close when every received line is used, returned, or written off.

## Holdings (“My materials”)

Web and mobile for users who can receive material:

- Items and quantities in hand, including serial numbers
- Source request and date
- Items awaiting receipt, pending customer approval, or return

**Visibility:** own holdings; supervisors see org unit; storekeepers/admins see utility-wide (within tenant), per permission.

## Purpose (on each request)

| Purpose | Who accepts work | Registered to |
|---------|-------------------|---------------|
| Customer work order | Customer | Customer + service connection |
| Network / plant | Supervisor | Work order + org unit / site |
| Internal use | Supervisor | User or org unit |
| Technician standing stock | N/A until used | Technician (custody location) |

Standing stock is requested/approved/received like any material; each later use still ties to a work order.

## Rules by work type

- **Meter installation:** technician selects only meters **in their holding**; after customer approval + manager finalize → install on connection.
- **Meter replacement:** same; old meter recorded removed → held → return (faulty/reusable).
- **Repair / customer work:** parts on customer approval screen with names and quantities.
- **Preventive / network:** supervisor accepts; no customer approval.
- **Meter reading:** normally no material.

## Customer registration

Material registers to the customer only after **customer approval** (or manager override) and **manager finalize**. Record includes: customer, connection, item/qty/serial, work order, technician, request, approval and processing times.

Connection owner changes do not rewrite history; connection history shows what was physically installed.

## When approval fails

- **Customer rejects:** reason required; nothing registered; items stay technician responsibility until rework or return.
- **Customer unavailable:** manager may accept immediately with reason + photos; history marks **manager override**.
- **Lost / damaged:** write-off with supervisor approval; never silent removal.

## Charging

- Item default: chargeable or free (+ price).
- Approver may override per request line with reason (warranty, utility fault, etc.).
- Customer sees charges before approving.
- Processing posts approved charges to invoice **once**; free items still registered.

## Offline (technician app)

- Local queue: request, confirm receipt, record use, return.
- Offline request not approved until server sync; approval/handover need connectivity.
- Server re-validates; conflicts (e.g. use > held) → supervisor; never silent drop.
- My materials: last sync + pending actions + last sync time.

## History (`material_events`)

Append-only events: who, what, when, from, to, quantity, serial, work order, customer, reason. Reversals are new events.

Views: by customer, connection, technician, item, serial, work order, store.

## Data model (new / extended)

| Artifact | Notes |
|----------|--------|
| `material_requests` | Requester, recipient, purpose, work order, org unit, status. `CUSTOMER_WORK_ORDER` requires an open work order in the same tenant and unit assigned to the recipient (`V095` FK). The requester picks from their open assigned work orders. |
| `work_orders` | Readable `work_order_number` (`WO-YYYY-00001`), unique per tenant (`V096`). |
| `material_request_lines` | Item; requested, approved, handed-over, received, returned, used, transferred quantities; current holder |
| `material_custody_transfers` | Holder-to-holder transfer; pending until recipient accepts |
| `stock_locations` | Extend: custody type, `holder_user_id` (user custody = location) |
| `stock_movements` | Extend: request, work order, recipient references |
| `customer_materials` | Final registration; customer, connection, source movement |
| `material_events` | Immutable history |

All tenant-scoped with RLS; **new Flyway migrations only** (never edit applied migrations).

## Backend (inventory module + integrations)

- APIs: request, approve, reject, hand over, receive, return, custody transfer (submit/accept/reject/cancel), holdings return, write-off
- Permissions: request, approve, issue, view holdings (tenant-configurable roles)
- Serial unit **transfers** between custody and store locations
- Change **parts-used** and **meter finalize** to consume **holder** balance (no double issue from store)
- Extend customer approval to all customer-purpose work orders
- Row locks on requests/stock during transitions; idempotent submissions

## UI

| Channel | Screens |
|---------|---------|
| Web | My materials, request/approval queues, store handover, holdings by user, customer material history |
| Technician app | Request, receive, use, return, my materials |
| Customer portal | Materials on work pending approval |

## Build order

1. Custody locations, serial transfers, requests + approval  
2. Handover, receipt, returns  
3. Use on work orders + meter flow from holdings  
4. Customer approval for all customer work + registration + charging  
5. History views and reports  

**Cutover:** count stock technicians already hold; finish or convert open work orders before enabling custody deductions.

## Acceptance tests (must pass)

- Nobody, including an administrator, can request material for another person.
- A holder can transfer received material only after it is in their custody; the recipient must accept before stock moves.
- Technician cannot use more than held.
- Two handovers cannot claim the same serial/last unit.
- Duplicate submission never moves stock twice.
- Rejected job registers nothing to customer.
- Store + holdings + installed + written-off reconcile with receipts/adjustments.
- Offline duplicate sync is idempotent.
- Holdings visibility respects org/tenant permissions.
- Customer charge appears on invoice exactly once.

## Related decisions

See `docs/adr/ADR-0005-material-request-custody-and-registration.md`.
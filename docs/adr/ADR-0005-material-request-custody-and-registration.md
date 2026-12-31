# ADR-0005: Material request, custody, and customer registration

| | |
|---|---|
| **Status** | Accepted |
| **Date** | 2026-12-24 |

## Context

Utility operations require traceability from storeroom to customer connection: who requested and approved material, who held it, which work order consumed it, and when it is registered to a customer (and optionally billed). Today AquaSense records store-level movements and issues parts from the warehouse on work order evidence; meters leave stock only when field work is processed after approval. There is no material request workflow, user custody locations, or unified customer material register.

## Decision

Adopt the end-to-end design in `docs/design/MATERIAL_REQUEST_HANDOVER_AND_REGISTRATION.md`:

1. **Material requests** with mandatory approval and separation of duties (requester ≠ approver, storekeeper ≠ recipient). Every person, including an administrator, requests material only for themselves.
2. **Custody stock locations** per holder (`holder_user_id`), moving stock store → holder → destination or return. A holder may transfer held stock to another member; the recipient must accept before custody moves.
3. **Reservations** on approval; handover/receive with partial receive and dispute handling.
4. **Work consumption** from holder balances; meter install/replace selects only held serials.
5. **`customer_materials`** registration only after customer acceptance (or documented manager override) and manager finalize.
6. **Append-only `material_events`** for audit and reconciliation.
7. **Offline-capable** technician actions with server-side re-validation and idempotency.
8. **Optional charging** per item/line with single invoice posting on finalize.

Implement in five phases per the design doc; extend the existing `inventory`, `maintenance`, `fieldwork`, `billing`, and mobile modules—no parallel inventory microservice.

## Alternatives considered

- Continue direct **issue from store** on evidence only — rejected: no request/approval/holder traceability.
- Separate **field inventory microservice** — rejected: violates modular monolith until proven scale need.
- **Skip customer approval** for materials — rejected; design requires customer-visible charges and registration timing.

## Consequences

- New schema and permissions; migrations and RLS policies required.
- **Breaking behavior change** for parts-used and meter processing (consume holder, not warehouse twice)—requires cutover inventory of technician-held stock.
- Flutter and web gain substantial new surfaces; field review flow gains material lines on customer approval.
- Reporting and NRW-style analytics can use `material_events` and `customer_materials`.

## Security implications

- Holdings and requests enforce tenant + organizational scope like other modules.
- Approver/recipient/storekeeper checks on every transition; no self-approval; no request-for-another.
- Custody transfers stay pending until the designated recipient accepts or rejects.
- Write-offs and manager overrides audited in `material_events`.

## Related requirements

`AGENTS.md` (multi-tenancy, audit, billing integrity); Phase 10 inventory/maintenance in `IMPLEMENTATION_ROADMAP.md`; existing `inventory.stockcount` / `fieldwork` patterns for approve/process separation.
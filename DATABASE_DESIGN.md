# AquaSense — Database Design

**Document:** `DATABASE_DESIGN.md`  
**Project:** AquaSense Smart Water Management ERP  
**Database:** PostgreSQL  
**Geospatial Extension:** PostGIS  
**Architecture:** Multi-Tenant SaaS + Modular Monolith  
**Migration Tool:** Flyway  
**Status:** Proposed Initial Database Design

---

# 1. Purpose

This document defines the database architecture and initial data model for AquaSense.

The database must support:

- Multiple independent SaaS tenants.
- Configurable organizational hierarchies.
- Dynamic users, roles, and permissions.
- Customer and water service management.
- Smart meter registration and device management.
- High-volume telemetry and historical readings.
- Water consumption calculations.
- Tariff management and billing.
- Payment processing and reconciliation.
- Inventory and maintenance.
- GIS and operational analytics.
- Auditing and security.

The database design must prioritize data integrity, tenant isolation, maintainability, scalability, and reliable business transactions.

This is the initial logical and physical design baseline. Detailed field constraints, indexes, and migrations must be finalized as individual modules are implemented.

# 2. Database Technology

| Technology | Purpose |
|---|---|
| PostgreSQL | Primary transactional database |
| PostGIS | Geographic data |
| TimescaleDB or PostgreSQL partitioning | Time-series optimization, if justified |
| Redis | Cache and temporary operational data |
| MinIO / S3 | Documents, images and other files |
| Flyway | Database versioning and migrations |

PostgreSQL is the authoritative source for business records.

Redis must not be used as the authoritative storage for customers, invoices, payments, or meter readings.

# 3. Database Design Principles

## 3.1 Multi-Tenant Data Isolation

Every tenant-owned business record must have a clear tenant ownership relationship.

The database must prevent one tenant from accessing another tenant's information.

## 3.2 Configurable Hierarchy

Organizational structures must be represented using configurable parent-child relationships.

Do not create fixed columns such as:

```text
region_id
zone_id
woreda_id
branch_id
```

Instead, use generic organizational units and configurable levels.

## 3.3 Referential Integrity

Use foreign keys for relationships between business entities.

Use unique constraints for identifiers that must not be duplicated within their defined scope.

## 3.4 Auditability

Important business records must preserve creation, modification, and historical information.

Financial records and meter readings must not be silently overwritten.

## 3.5 UUID Identifiers

Use UUID primary keys for most business entities.

UUIDs simplify distributed integration and reduce dependence on predictable sequential identifiers.

## 3.6 Data Types

Use appropriate database types:

- `UUID` for entity identifiers.
- `NUMERIC` for financial and precise measurement values.
- `TIMESTAMPTZ` for timestamps.
- `BOOLEAN` for true/false values.
- `JSONB` for genuinely flexible configuration and metadata.
- `GEOGRAPHY` or `GEOMETRY` for geographic data.

Do not use floating-point types for financial calculations.

# 4. High-Level Database Modules

The database is divided into logical business domains.

```text
AquaSense Database
│
├── Platform
│   ├── tenants
│   ├── tenant_settings
│   └── subscriptions
│
├── Organization
│   ├── organization_levels
│   ├── organization_units
│   └── organization_relationships
│
├── Identity and Authorization
│   ├── users
│   ├── roles
│   ├── permissions
│   ├── user_roles
│   └── role_permissions
│
├── Customer and Utility
│   ├── customers
│   ├── customer_accounts
│   ├── service_connections
│   └── service_areas
│
├── Device Management
│   ├── device_models
│   ├── devices
│   ├── device_credentials
│   └── device_installations
│
├── Metering
│   ├── meter_readings
│   ├── consumption_records
│   └── meter_alerts
│
├── Billing
│   ├── tariff_plans
│   ├── tariff_rules
│   ├── billing_periods
│   ├── invoices
│   └── invoice_items
│
├── Payments
│   ├── payment_transactions
│   ├── payment_allocations
│   └── payment_reconciliations
│
├── Operations
│   ├── inventory_items
│   ├── stock_locations
│   ├── stock_movements
│   ├── material_requests
│   ├── material_custody_transfers
│   ├── maintenance_requests
│   └── work_orders
│
├── GIS
│   ├── geographic_assets
│   └── service_boundaries
│
└── Audit and Integration
    ├── audit_logs
    ├── integration_events
    └── processed_messages
```

The diagram describes logical ownership, not necessarily separate PostgreSQL databases or schemas.

# 5. Multi-Tenant Data Model

## 5.1 Tenants

The `tenants` table represents SaaS customers.

A tenant may represent a water utility or another independently managed customer, depending on the commercial and operational model.

### Table: `tenants`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| name | VARCHAR(200) | Tenant name |
| code | VARCHAR(50) | Unique tenant code |
| status | VARCHAR(30) | ACTIVE, SUSPENDED, INACTIVE |
| contact_email | VARCHAR(255) | Contact email |
| contact_phone | VARCHAR(30) | Contact phone |
| timezone | VARCHAR(100) | Tenant timezone |
| currency_code | VARCHAR(3) | Default currency |
| created_at | TIMESTAMPTZ | Creation time |
| updated_at | TIMESTAMPTZ | Last update |

Constraints:

- Primary key on `id`.
- Unique `code`.
- Validated tenant status.
- Required tenant name.

## 5.2 Tenant Settings

### Table: `tenant_settings`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant reference |
| setting_key | VARCHAR(150) | Setting name |
| setting_value | JSONB | Setting value |
| created_at | TIMESTAMPTZ | Creation time |
| updated_at | TIMESTAMPTZ | Update time |

Unique constraint:

```text
UNIQUE (tenant_id, setting_key)
```

Use this table for configurable tenant-level settings, not for arbitrary storage of critical business records.

# 6. Configurable Organization Hierarchy

## 6.1 Organization Levels

### Table: `organization_levels`

Defines organizational level types for a tenant.

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant reference |
| name | VARCHAR(100) | Level name |
| code | VARCHAR(50) | Level code |
| depth | INTEGER | Configured hierarchy depth |
| created_at | TIMESTAMPTZ | Creation time |

Example:

```text
Tenant A:
  Level 1 = Region
  Level 2 = Zone
  Level 3 = Woreda
  Level 4 = Service Center

Tenant B:
  Level 1 = District
  Level 2 = Branch
```

## 6.2 Organization Units

### Table: `organization_units`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant reference |
| level_id | UUID | Organization level |
| parent_id | UUID | Parent unit |
| name | VARCHAR(200) | Unit name |
| code | VARCHAR(100) | Unit code |
| description | TEXT | Description |
| status | VARCHAR(30) | ACTIVE or INACTIVE |
| created_at | TIMESTAMPTZ | Creation time |
| updated_at | TIMESTAMPTZ | Update time |

Important constraints:

- Parent and child must belong to the same tenant.
- Parent-child relationships must follow the configured hierarchy.
- Circular relationships must be prevented.
- Unit codes should be unique within their intended organizational scope.

A tenant-aware composite foreign key should be used where appropriate.

## 6.3 Hierarchy Querying

For efficient hierarchy traversal, PostgreSQL recursive CTEs can be used.

Example:

```sql
WITH RECURSIVE organization_tree AS (
    SELECT id, parent_id, name, tenant_id
    FROM organization_units
    WHERE id = :organization_id
      AND tenant_id = :tenant_id

    UNION ALL

    SELECT child.id,
           child.parent_id,
           child.name,
           child.tenant_id
    FROM organization_units child
    INNER JOIN organization_tree parent
        ON child.parent_id = parent.id
       AND child.tenant_id = parent.tenant_id
)
SELECT *
FROM organization_tree;
```

For frequently executed descendant queries, evaluate a closure table or materialized path approach.

Do not introduce multiple hierarchy storage strategies without a defined requirement.

# 7. Identity and Authorization Data Model

Keycloak manages authentication identities. AquaSense stores application-specific user profiles and business authorization information.

## 7.1 Users

### Table: `users`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| identity_provider_id | VARCHAR(150) | Keycloak subject identifier |
| email | VARCHAR(255) | Email |
| full_name | VARCHAR(200) | Full name |
| phone | VARCHAR(30) | Phone |
| status | VARCHAR(30) | Account status |
| created_at | TIMESTAMPTZ | Creation time |
| updated_at | TIMESTAMPTZ | Update time |

The identity provider ID must be unique.

When present, email must be unique among users. Comparison is case-insensitive. Blank emails are stored as null. Migration `V092__delete_duplicate_email_users.sql` removes extra user rows that still share an email (keeping the account with active membership, verified phone, or earliest registration) and merges tenant memberships and role assignments onto the keeper before delete.

A user may require multiple tenant memberships. Do not assume that one global user profile must belong to only one tenant.

## 7.2 Tenant Memberships

### Table: `tenant_memberships`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| user_id | UUID | User |
| status | VARCHAR(30) | Membership status |
| created_at | TIMESTAMPTZ | Creation time |

Unique constraint:

```text
UNIQUE (tenant_id, user_id)
```

## 7.3 User Organization Assignments

### Table: `user_organization_assignments`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| user_id | UUID | User |
| organization_unit_id | UUID | Organization unit |
| assignment_type | VARCHAR(50) | Assignment type |
| valid_from | TIMESTAMPTZ | Start date |
| valid_until | TIMESTAMPTZ | Optional end date |

## 7.4 Roles

### Table: `roles`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant, nullable for platform roles |
| name | VARCHAR(100) | Role name |
| code | VARCHAR(100) | Role code |
| description | TEXT | Description |
| status | VARCHAR(30) | Status |

## 7.5 Permissions

### Table: `permissions`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| code | VARCHAR(150) | Permission code |
| module | VARCHAR(100) | Business module |
| action | VARCHAR(100) | Permitted action |
| description | TEXT | Description |

Permission definitions may be global, while role assignments are tenant-specific.

## 7.6 Role Permissions

### Table: `role_permissions`

| Column | Type | Description |
|---|---|---|
| role_id | UUID | Role |
| permission_id | UUID | Permission |

Composite primary key:

```text
PRIMARY KEY (role_id, permission_id)
```

## 7.7 User Roles

### Table: `user_roles`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| user_id | UUID | User |
| role_id | UUID | Role |
| organization_unit_id | UUID | Optional scope |
| assigned_by | UUID | Assigning user |
| created_at | TIMESTAMPTZ | Assignment time |

Role assignments must be validated against tenant membership and organizational scope.

## 7.8 Attribute-Based Policies

### Table: `authorization_policies`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| name | VARCHAR(150) | Policy name |
| resource_type | VARCHAR(100) | Resource type |
| action | VARCHAR(100) | Action |
| policy_definition | JSONB | Validated policy configuration |
| status | VARCHAR(30) | Status |

Do not execute arbitrary SQL or arbitrary code stored in JSONB policies. Use a constrained policy language or validated policy structure.

# 8. Customer and Service Management

## 8.1 Customers

### Table: `customers`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| customer_number | VARCHAR(100) | Customer identifier |
| customer_type | VARCHAR(50) | Individual, business, institution, etc. |
| full_name | VARCHAR(200) | Customer name |
| phone | VARCHAR(30) | Contact number |
| email | VARCHAR(255) | Email |
| address | TEXT | Address |
| status | VARCHAR(30) | Customer status |
| created_at | TIMESTAMPTZ | Creation time |
| updated_at | TIMESTAMPTZ | Update time |

Unique constraint:

```text
UNIQUE (tenant_id, customer_number)
```

## 8.2 Customer Accounts

### Table: `customer_accounts`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| customer_id | UUID | Customer |
| account_number | VARCHAR(100) | Account number |
| account_type | VARCHAR(50) | Account type |
| status | VARCHAR(30) | Account status |
| opened_at | TIMESTAMPTZ | Opening time |
| closed_at | TIMESTAMPTZ | Optional closing time |

A customer may have multiple accounts if business rules require it.

## 8.3 Service Connections

### Table: `service_connections`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| customer_id | UUID | Customer |
| account_id | UUID | Customer account |
| organization_unit_id | UUID | Responsible unit |
| connection_number | VARCHAR(100) | Connection identifier |
| service_type | VARCHAR(50) | Service type |
| status | VARCHAR(30) | Connection status |
| installed_at | TIMESTAMPTZ | Installation date |
| location | GEOGRAPHY(Point, 4326) | Geographic location |
| created_at | TIMESTAMPTZ | Creation time |

Unique constraint:

```text
UNIQUE (tenant_id, connection_number)
```

A service connection is not the same thing as a meter. A connection can have different meters over time.

# 9. Device Management

## 9.1 Device Models

### Table: `device_models`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| manufacturer | VARCHAR(150) | Manufacturer |
| model_name | VARCHAR(150) | Model |
| hardware_version | VARCHAR(100) | Hardware version |
| protocol | VARCHAR(50) | Communication protocol |
| capabilities | JSONB | Supported device capabilities |
| created_at | TIMESTAMPTZ | Creation time |

Device models may be platform-level reference data or tenant-specific depending on the procurement model.

## 9.2 Devices

### Table: `devices`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| device_model_id | UUID | Device model |
| serial_number | VARCHAR(150) | Physical serial number |
| external_device_id | VARCHAR(150) | Communication identifier |
| status | VARCHAR(30) | Device status |
| firmware_version | VARCHAR(100) | Firmware version |
| last_seen_at | TIMESTAMPTZ | Last communication |
| created_at | TIMESTAMPTZ | Registration time |
| updated_at | TIMESTAMPTZ | Update time |

Unique identifiers must be scoped appropriately. Whether serial numbers are globally unique or tenant-unique must be confirmed from the hardware and procurement requirements.

## 9.3 Device Credentials

### Table: `device_credentials`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| device_id | UUID | Device |
| credential_type | VARCHAR(50) | Credential type |
| secret_reference | VARCHAR(255) | Reference to secret storage |
| created_at | TIMESTAMPTZ | Creation time |
| expires_at | TIMESTAMPTZ | Optional expiry |
| revoked_at | TIMESTAMPTZ | Optional revocation |

Do not store plaintext device passwords or private keys.

Use protected secret storage and reference the secret from the database.

## 9.4 Device Installations

### Table: `device_installations`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| device_id | UUID | Device |
| service_connection_id | UUID | Service connection |
| installed_at | TIMESTAMPTZ | Installation date |
| removed_at | TIMESTAMPTZ | Removal date |
| installation_status | VARCHAR(30) | Status |
| installed_by | UUID | Responsible user |
| notes | TEXT | Notes |

Installation history must be preserved.

Do not overwrite historical device-to-connection assignments.

A device must not have overlapping active installations unless an explicitly supported hardware configuration permits it.

# 10. Metering and Telemetry

## 10.1 Meter Readings

### Table: `meter_readings`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| device_id | UUID | Device |
| installation_id | UUID | Device installation |
| message_id | VARCHAR(150) | Unique message identifier |
| sequence_number | BIGINT | Optional device sequence |
| reading_value | NUMERIC(20,6) | Cumulative meter reading |
| reading_unit | VARCHAR(20) | Unit |
| measured_at | TIMESTAMPTZ | Device measurement time |
| received_at | TIMESTAMPTZ | Server reception time |
| validation_status | VARCHAR(30) | Validation status |
| raw_payload_reference | UUID | Optional raw payload reference |
| created_at | TIMESTAMPTZ | Record creation |

Important requirements:

- Reading values must use an appropriate numeric type.
- Preserve both measurement time and server reception time.
- Duplicate detection must use the correct device/message identity scope.
- Invalid readings must remain traceable.
- Reading history must not be silently overwritten.

A possible uniqueness rule is:

```text
UNIQUE (tenant_id, device_id, message_id)
```

The actual uniqueness key must reflect the device protocol.

## 10.2 Raw Telemetry

If raw payload retention is required, store the original message in a dedicated telemetry archive or object storage.

Do not place unbounded raw telemetry JSON into the primary transactional tables.

Maintain a reference between the processed reading and its original payload where required.

## 10.3 Consumption Records

### Table: `consumption_records`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| service_connection_id | UUID | Connection |
| device_id | UUID | Device |
| start_reading_id | UUID | Starting reading |
| end_reading_id | UUID | Ending reading |
| period_start | TIMESTAMPTZ | Period start |
| period_end | TIMESTAMPTZ | Period end |
| consumption_value | NUMERIC(20,6) | Calculated usage |
| consumption_unit | VARCHAR(20) | Measurement unit |
| calculation_status | VARCHAR(30) | Status |
| created_at | TIMESTAMPTZ | Creation time |

Consumption should be derived from validated readings and approved calculation rules.

Recalculation must preserve traceability to the readings and calculation version used.

# 11. Tariff and Billing

## 11.1 Tariff Plans

### Table: `tariff_plans`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| name | VARCHAR(150) | Tariff name |
| code | VARCHAR(100) | Tariff code |
| description | TEXT | Description |
| effective_from | TIMESTAMPTZ | Effective start |
| effective_until | TIMESTAMPTZ | Optional end |
| status | VARCHAR(30) | Status |
| created_at | TIMESTAMPTZ | Creation time |

## 11.2 Tariff Rules

### Table: `tariff_rules`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tariff_plan_id | UUID | Tariff plan |
| minimum_usage | NUMERIC(20,6) | Minimum usage |
| maximum_usage | NUMERIC(20,6) | Maximum usage |
| unit_price | NUMERIC(20,6) | Price per unit |
| fixed_charge | NUMERIC(20,6) | Fixed charge |
| calculation_type | VARCHAR(50) | Calculation method |

Tariff rules must support the approved billing policy.

More complex tariff models may require additional rule tables rather than one oversized JSON configuration.

## 11.3 Billing Periods

### Table: `billing_periods`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| name | VARCHAR(100) | Period name |
| start_date | DATE | Start date |
| end_date | DATE | End date |
| status | VARCHAR(30) | Status |
| created_at | TIMESTAMPTZ | Creation time |

## 11.4 Invoices

### Table: `invoices`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| customer_id | UUID | Customer |
| customer_account_id | UUID | Account |
| service_connection_id | UUID | Connection |
| billing_period_id | UUID | Billing period |
| invoice_number | VARCHAR(100) | Invoice number |
| issue_date | DATE | Issue date |
| due_date | DATE | Due date |
| subtotal | NUMERIC(20,2) | Subtotal |
| tax_amount | NUMERIC(20,2) | Tax |
| total_amount | NUMERIC(20,2) | Total |
| paid_amount | NUMERIC(20,2) | Allocated payments |
| currency_code | VARCHAR(3) | Currency |
| status | VARCHAR(30) | Invoice status |
| created_at | TIMESTAMPTZ | Creation time |

Unique constraint:

```text
UNIQUE (tenant_id, invoice_number)
```

The invoice must preserve the tariff version, reading references, and calculation details used to generate it.

## 11.5 Invoice Items

### Table: `invoice_items`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| invoice_id | UUID | Invoice |
| description | VARCHAR(255) | Item description |
| quantity | NUMERIC(20,6) | Quantity |
| unit_price | NUMERIC(20,6) | Unit price |
| amount | NUMERIC(20,2) | Calculated amount |
| source_reference | UUID | Source business record |

Invoice items should preserve historical pricing information.

Do not recalculate historical invoice totals using current tariff rules.

# 12. Payment Management

## 12.1 Payment Transactions

### Table: `payment_transactions`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| customer_id | UUID | Customer |
| provider | VARCHAR(100) | Payment provider |
| provider_reference | VARCHAR(200) | Provider transaction reference |
| idempotency_key | VARCHAR(200) | Idempotency key |
| amount | NUMERIC(20,2) | Amount |
| currency_code | VARCHAR(3) | Currency |
| status | VARCHAR(30) | Payment status |
| received_at | TIMESTAMPTZ | Payment time |
| verified_at | TIMESTAMPTZ | Verification time |
| created_at | TIMESTAMPTZ | Creation time |

## 12.2 Payment Allocations

### Table: `payment_allocations`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| payment_transaction_id | UUID | Payment |
| invoice_id | UUID | Invoice |
| allocated_amount | NUMERIC(20,2) | Allocated amount |
| created_at | TIMESTAMPTZ | Allocation time |

This separates the payment transaction from its invoice allocation.

One payment may be allocated across multiple invoices if the business rules permit it.

## 12.3 Payment Reconciliation

### Table: `payment_reconciliations`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| payment_transaction_id | UUID | Payment |
| reconciliation_reference | VARCHAR(200) | Reference |
| status | VARCHAR(30) | Reconciliation status |
| reconciled_by | UUID | Responsible user |
| reconciled_at | TIMESTAMPTZ | Reconciliation time |
| notes | TEXT | Notes |

Payment records must not be deleted to resolve discrepancies. Use explicit reversals and adjustment records.

# 13. Inventory Management

## 13.1 Inventory Items

### Table: `inventory_items`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| item_code | VARCHAR(100) | Item code |
| name | VARCHAR(200) | Item name |
| category | VARCHAR(100) | Category |
| unit_of_measure | VARCHAR(30) | Unit |
| minimum_stock | NUMERIC(20,4) | Low-stock threshold |
| status | VARCHAR(30) | Status |

## 13.2 Stock Locations

### Table: `stock_locations`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| organization_unit_id | UUID | Responsible unit |
| name | VARCHAR(150) | Location name |
| code | VARCHAR(100) | Location code |
| status | VARCHAR(30) | Status |
| location_type | VARCHAR(30) | `WAREHOUSE` or `CUSTODY` |
| holder_user_id | UUID | Required when `location_type` is `CUSTODY` |

## 13.3 Stock Movements

### Table: `stock_movements`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| inventory_item_id | UUID | Item |
| stock_location_id | UUID | Location |
| movement_type | VARCHAR(50) | Receipt, issue, transfer, adjustment |
| quantity | NUMERIC(20,4) | Quantity |
| reference_number | VARCHAR(150) | Transaction reference |
| performed_by | UUID | Responsible user |
| created_at | TIMESTAMPTZ | Movement time |

Inventory balances should be derived from validated stock movements or maintained through a transactionally consistent balance mechanism.

Do not update inventory balances without recording the corresponding stock movement.

## 13.3.1 Material requests and custody transfers

Each person requests material only for themselves, including administrators. After receipt, stock sits in that person's custody location. Moving held stock to another member uses `material_custody_transfers`: the sender's quantity is reserved until the designated recipient accepts. Request lines record `transferred_quantity` and `current_holder_user_id`.

## 13.4 Stock counts

`stock_count_lines.system_quantity_on_hand`, `counted_quantity` and `variance_quantity` use `NUMERIC(20,4)` to match movements and balances (Flyway `V071`). The migration widens existing columns without recomputing historical snapshots or altering posted movements. It cannot reconstruct digits previously rounded away. Schedule the table rewrite during a low-traffic period for large installations.

# 14. Maintenance Management

## 14.1 Maintenance Requests

### Table: `maintenance_requests`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| device_id | UUID | Related device |
| service_connection_id | UUID | Related connection |
| reported_by | UUID | Reporter |
| issue_type | VARCHAR(100) | Issue category |
| description | TEXT | Issue description |
| priority | VARCHAR(30) | Priority |
| status | VARCHAR(30) | Request status |
| created_at | TIMESTAMPTZ | Creation time |

## 14.2 Work Orders

### Table: `work_orders`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| maintenance_request_id | UUID | Request |
| assigned_to | UUID | Technician |
| organization_unit_id | UUID | Responsible unit |
| status | VARCHAR(30) | Work order status |
| scheduled_at | TIMESTAMPTZ | Schedule |
| completed_at | TIMESTAMPTZ | Completion |
| notes | TEXT | Work notes |

Work order history and status changes should be preserved.

# 15. GIS and Geographic Data

PostGIS should be used for geographic information.

Possible tables:

## 15.1 Geographic Assets

### Table: `geographic_assets`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| organization_unit_id | UUID | Organization |
| asset_type | VARCHAR(100) | Asset type |
| name | VARCHAR(200) | Name |
| location | GEOGRAPHY(Point, 4326) | Geographic point |
| metadata | JSONB | Additional attributes |

## 15.2 Service Boundaries

### Table: `service_boundaries`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant |
| organization_unit_id | UUID | Organization |
| name | VARCHAR(200) | Boundary name |
| boundary | GEOGRAPHY(MultiPolygon, 4326) | Geographic boundary |

Use spatial indexes for geographic queries.

# 16. Audit and Integration

## 16.1 Audit Logs

### Table: `audit_logs`

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant, nullable for platform events |
| actor_user_id | UUID | User |
| action | VARCHAR(150) | Action |
| resource_type | VARCHAR(100) | Resource |
| resource_id | UUID | Resource identifier |
| organization_unit_id | UUID | Scope |
| old_values | JSONB | Previous values |
| new_values | JSONB | New values |
| ip_address | INET | Source address |
| correlation_id | VARCHAR(150) | Request correlation |
| created_at | TIMESTAMPTZ | Event time |

Audit logs must be protected from unauthorized modification.

Sensitive fields must be redacted from audit payloads.

## 16.2 Integration Events

### Table: `integration_events`

Supports reliable event publishing and integration.

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| tenant_id | UUID | Tenant context |
| aggregate_type | VARCHAR(100) | Aggregate type |
| aggregate_id | UUID | Aggregate identifier |
| event_type | VARCHAR(150) | Event type |
| event_version | INTEGER | Schema version |
| payload | JSONB | Event payload |
| created_at | TIMESTAMPTZ | Creation time |
| published_at | TIMESTAMPTZ | Publication time |
| status | VARCHAR(30) | Publishing status |

This table may implement the transactional outbox pattern.

## 16.3 Processed Messages

### Table: `processed_messages`

Stores message-processing identifiers for idempotent consumers.

| Column | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| consumer_name | VARCHAR(150) | Consumer |
| message_id | VARCHAR(200) | Message identifier |
| processed_at | TIMESTAMPTZ | Processing time |

Unique constraint:

```text
UNIQUE (consumer_name, message_id)
```

The tenant context should also be included in uniqueness where the message identifier is only tenant-scoped.

# 17. Database Relationships

The following diagram shows the main business relationships.

```mermaid id="q2z0ap"
erDiagram
    TENANTS ||--o{ ORGANIZATION_UNITS : contains
    TENANTS ||--o{ CUSTOMERS : owns
    TENANTS ||--o{ DEVICES : owns
    TENANTS ||--o{ SERVICE_CONNECTIONS : manages

    ORGANIZATION_UNITS ||--o{ ORGANIZATION_UNITS : parent
    ORGANIZATION_UNITS ||--o{ USER_ORGANIZATION_ASSIGNMENTS : scopes

    USERS ||--o{ TENANT_MEMBERSHIPS : joins
    TENANTS ||--o{ TENANT_MEMBERSHIPS : has

    CUSTOMERS ||--o{ CUSTOMER_ACCOUNTS : owns
    CUSTOMERS ||--o{ SERVICE_CONNECTIONS : has
    SERVICE_CONNECTIONS ||--o{ DEVICE_INSTALLATIONS : receives
    DEVICES ||--o{ DEVICE_INSTALLATIONS : installed

    DEVICES ||--o{ METER_READINGS : produces
    SERVICE_CONNECTIONS ||--o{ CONSUMPTION_RECORDS : records

    TENANTS ||--o{ TARIFF_PLANS : defines
    TARIFF_PLANS ||--o{ TARIFF_RULES : contains
    BILLING_PERIODS ||--o{ INVOICES : contains
    CUSTOMERS ||--o{ INVOICES : receives
    INVOICES ||--o{ INVOICE_ITEMS : contains

    INVOICES ||--o{ PAYMENT_ALLOCATIONS : receives
    PAYMENT_TRANSACTIONS ||--o{ PAYMENT_ALLOCATIONS : allocated
```

# 18. Tenant Isolation Strategy

The initial recommendation is a shared PostgreSQL database with shared tables and explicit `tenant_id` columns, subject to a formal security and workload assessment.

Advantages:

- Lower operational overhead.
- Easier centralized upgrades.
- Simpler cross-module transactions.
- Efficient resource utilization.

Disadvantages:

- Requires strict tenant isolation.
- Queries must consistently apply tenant context.
- Database policies and connection pooling require careful design.
- Large tenants may require later partitioning or isolation.

## 18.1 Composite Foreign Keys

For tenant-owned relationships, use composite foreign keys to prevent cross-tenant references.

Example:

```sql
CREATE TABLE customers (
    id UUID NOT NULL PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    customer_number VARCHAR(100) NOT NULL,
    CONSTRAINT uq_customer_tenant_id
        UNIQUE (tenant_id, id),
    CONSTRAINT uq_customer_number
        UNIQUE (tenant_id, customer_number)
);

CREATE TABLE service_connections (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    connection_number VARCHAR(100) NOT NULL,

    CONSTRAINT uq_connection_tenant_id
        UNIQUE (tenant_id, id),

    CONSTRAINT fk_connection_customer
        FOREIGN KEY (tenant_id, customer_id)
        REFERENCES customers (tenant_id, id),

    CONSTRAINT uq_connection_number
        UNIQUE (tenant_id, connection_number)
);
```

This prevents a service connection belonging to one tenant from referencing a customer belonging to another tenant.

Apply this pattern consistently to important tenant-owned relationships.

## 18.2 PostgreSQL Row-Level Security

Consider Row-Level Security for additional database-level protection.

Conceptual example:

```sql
ALTER TABLE customers ENABLE ROW LEVEL SECURITY;

ALTER TABLE customers FORCE ROW LEVEL SECURITY;

CREATE POLICY customer_tenant_policy
ON customers
USING (
    tenant_id =
    NULLIF(current_setting('app.tenant_id', true), '')::UUID
)
WITH CHECK (
    tenant_id =
    NULLIF(current_setting('app.tenant_id', true), '')::UUID
);
```

The application must establish tenant context transactionally:

```sql
SELECT set_config('app.tenant_id', :tenant_id, true);
```

Important implementation requirements:

- Use transaction-scoped context.
- Never rely on persistent connection-session state.
- Clear or reset context safely.
- Do not let untrusted clients set arbitrary tenant context.
- Use an application database role without `BYPASSRLS`.
- Test behavior with the actual connection pool.
- Ensure background jobs establish their own validated tenant context.

RLS is an additional security layer, not a substitute for application authorization.

# 19. Indexing Strategy

Indexes must support the most common access patterns.

Examples:

```sql
CREATE INDEX idx_customers_tenant
ON customers (tenant_id);

CREATE INDEX idx_devices_tenant_status
ON devices (tenant_id, status);

CREATE INDEX idx_readings_device_measured
ON meter_readings (tenant_id, device_id, measured_at DESC);

CREATE INDEX idx_invoices_customer_date
ON invoices (tenant_id, customer_id, issue_date DESC);

CREATE INDEX idx_connections_org
ON service_connections (tenant_id, organization_unit_id);

CREATE INDEX idx_maintenance_status
ON work_orders (tenant_id, status);
```

For PostGIS:

```sql
CREATE INDEX idx_service_connection_location
ON service_connections
USING GIST (location);
```

Index creation must be guided by actual query patterns and query plans.

Avoid unnecessary indexes on frequently updated, high-volume tables.

# 20. Time-Series Partitioning and Retention

Meter readings may become one of the largest tables.

Evaluate partitioning by measurement time.

Example:

```sql
CREATE TABLE meter_readings (
    id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    device_id UUID NOT NULL,
    measured_at TIMESTAMPTZ NOT NULL,
    reading_value NUMERIC(20,6) NOT NULL,
    message_id VARCHAR(150) NOT NULL,
    PRIMARY KEY (id, measured_at)
) PARTITION BY RANGE (measured_at);
```

Example monthly partition:

```sql
CREATE TABLE meter_readings_2027_01
PARTITION OF meter_readings
FOR VALUES FROM ('2027-01-01')
TO ('2027-02-01');
```

Important:

- PostgreSQL partitioned-table uniqueness constraints must include the partition key.
- Device/message uniqueness must be designed accordingly.
- A separate deduplication mechanism may be necessary.
- Partition creation should be automated and monitored.
- Retention and archival policies must be approved.
- Historical readings required for billing or legal purposes must not be deleted without an approved policy.

Do not partition every table automatically.

# 21. Data Integrity Rules

The following rules are mandatory.

## Customer

- Customer numbers must be unique within their tenant.
- Customer records must belong to a valid tenant.
- Customer account relationships must be valid.

## Organization

- Parent and child units must belong to the same tenant.
- Circular hierarchy relationships are prohibited.
- Organization assignments must belong to the user's tenant.

## Devices

- Device identities must be unique within their defined scope.
- Device installation history must be preserved.
- Device-to-connection relationships must be tenant-safe.

## Meter readings

- Reading values must be non-negative where the meter specification requires it.
- Measurement units must be validated.
- Duplicate messages must not create duplicate accepted readings.
- Invalid readings must remain traceable.

## Billing

- Invoice totals must reconcile with invoice items.
- Historical tariff details must be preserved.
- Duplicate invoices must be prevented.
- Financial amounts must use decimal arithmetic.

## Payments

- Payment references must be unique within the appropriate provider and tenant scope.
- Duplicate callbacks must not create duplicate transactions.
- Allocations must not exceed the available payment amount.
- Refunds and reversals must be traceable.

## Inventory

- Stock movements must be recorded.
- Stock balances must remain transactionally consistent.
- Negative stock must follow an explicit business policy.

# 22. Database Naming Conventions

Use:

- `snake_case` for table names.
- `snake_case` for column names.
- Plural table names.
- `id` for primary keys.
- `tenant_id` for tenant ownership.
- `created_at` and `updated_at` for timestamps.
- Explicit foreign-key names where useful.

Examples:

```text
organization_units
service_connections
meter_readings
payment_transactions
maintenance_requests
```

Avoid:

- Mixed naming conventions.
- Unexplained abbreviations.
- Generic table names such as `data`, `items`, or `records`.
- Business-specific meaning hidden in ambiguous column names.

# 23. Migration Management

Flyway must manage database schema changes.

Proposed structure:

```text
src/main/resources/db/migration/
├── V001__create_tenants.sql
├── V002__create_organization_tables.sql
├── V003__create_identity_tables.sql
├── V004__create_customer_tables.sql
├── V005__create_device_tables.sql
├── V006__create_metering_tables.sql
├── V007__create_billing_tables.sql
└── V008__create_payment_tables.sql
```

Migration requirements:

- Migrations are version-controlled.
- Applied migrations are immutable.
- Changes are tested against realistic data.
- Destructive operations require an explicit migration plan.
- Large table changes should consider locking and downtime.
- Production migrations must be reviewed.
- Backup and rollback/recovery procedures must be available.

Prefer forward-fix migrations for production data changes instead of assuming every migration can be rolled back safely.

# 24. Database Backup and Recovery

Implement:

- Automated PostgreSQL backups.
- Point-in-time recovery where required.
- Encrypted backups.
- Off-site or isolated backup copies.
- Backup access controls.
- Restoration testing.
- Documented retention policies.

Establish RPO and RTO based on operational requirements.

A successful backup job does not prove recoverability. Regular restore tests are mandatory.

# 25. Database Performance and Scaling

Monitor:

- Query execution time.
- Slow queries.
- Connection pool utilization.
- Lock contention.
- Database storage.
- Index usage.
- Table growth.
- Telemetry ingestion rates.
- Partition growth.
- Vacuum and maintenance activity.

Scaling strategies may include:

- Query optimization.
- Index improvements.
- Time-based partitioning.
- Read replicas.
- Data archival.
- Separate telemetry storage.
- Workload-specific service extraction.
- Dedicated databases for tenants with exceptional requirements.

Scaling decisions must be based on measured workload.

# 26. Implementation Order

Implement the database in the following order:

| Order | Domain | Dependency |
|---|---|---|
| 1 | Tenants | Foundation |
| 2 | Organization hierarchy | Tenants |
| 3 | Users and memberships | Tenants |
| 4 | Roles and permissions | Identity |
| 5 | Customers and accounts | Tenants, organization |
| 6 | Service connections | Customers |
| 7 | Device models and devices | Tenants |
| 8 | Device installations | Devices, connections |
| 9 | Meter readings | Devices |
| 10 | Consumption records | Meter readings |
| 11 | Tariffs and billing periods | Customers, consumption |
| 12 | Invoices and invoice items | Billing |
| 13 | Payments and allocations | Invoices |
| 14 | Inventory | Tenants, organization |
| 15 | Maintenance | Devices, connections |
| 16 | GIS | Tenants, organization |
| 17 | Audit and integration | Shared infrastructure |

Build and test each domain incrementally.

# 27. Open Database Design Decisions

The following decisions require confirmation before the related schema is finalized.

1. **Tenant model:** Does one tenant represent one water utility or can one tenant manage multiple utilities?
2. **User membership:** Can one user work across multiple tenants?
3. **Organization hierarchy:** Can organizational units be moved while preserving historical reporting structures?
4. **Customer accounts:** Can a customer own multiple service connections and billing accounts?
5. **Meters:** Does the actual hardware expose cumulative readings, interval readings, or both?
6. **Telemetry identity:** Does the device protocol provide unique message IDs or sequence numbers?
7. **Reading units:** Which measurement units and conversion rules are required?
8. **Billing:** Which tariff models, billing cycles, taxes, and rounding rules must be supported?
9. **Payments:** Which payment providers and reconciliation formats will be integrated?
10. **Data retention:** How long must raw telemetry, validated readings, invoices, and audit records be retained?
11. **GIS:** What geographic network assets and boundaries must be managed?
12. **Scale:** What are the expected initial and maximum meter counts and telemetry frequency?

These questions must be resolved through business requirements and ADRs rather than assumptions embedded in database migrations.

# 28. Final Database Design Principles

1. Every tenant-owned record must have enforceable tenant ownership.
2. Tenant isolation must be tested at both application and database levels.
3. Organizational hierarchy must be configurable.
4. Authentication identity and business authorization must remain clearly separated.
5. Customer, service connection, and meter must be separate entities.
6. Meter installation and replacement history must be preserved.
7. Meter readings must be traceable and idempotently processed.
8. Billing calculations must preserve their historical inputs and rules.
9. Financial records must be auditable.
10. High-volume telemetry must be designed for efficient storage and retrieval.
11. Database migrations must be controlled and versioned.
12. Schema optimization must follow actual workload measurements.

**This document establishes the proposed database baseline for AquaSense. The actual SQL schema must be implemented incrementally after the relevant business rules, hardware protocol, and tenant model have been confirmed.**
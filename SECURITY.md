# AquaSense — Security Standards

**Document:** `SECURITY.md`  
**Project:** AquaSense Smart Water Management ERP  
**Security Model:** Defense in Depth  
**Deployment:** Multi-Tenant SaaS  
**Status:** Proposed Security Baseline

---

# 1. Purpose

This document defines the security standards and requirements for developing, deploying, and operating AquaSense.

AquaSense manages sensitive utility information, customer records, smart meter telemetry, financial transactions, and operational infrastructure. Security must therefore be implemented across every layer of the system.

The objectives are to:

- Protect customer and utility data.
- Prevent unauthorized access between tenants.
- Secure user identities and application permissions.
- Protect smart meters and IoT communication.
- Preserve billing and payment integrity.
- Prevent unauthorized system modifications.
- Maintain auditability and accountability.
- Protect infrastructure and application availability.
- Support secure SaaS operations at national scale.

Security is a mandatory development requirement, not an optional feature.

# 2. Security Principles

All AquaSense development must follow these principles.

## 2.1 Defense in Depth

Never depend on a single security mechanism.

Use multiple layers of protection:

- Network security.
- Authentication.
- Authorization.
- Tenant isolation.
- Input validation.
- Database security.
- Encryption.
- Audit logging.
- Monitoring.
- Backup and recovery.

## 2.2 Least Privilege

Users, services, devices, and administrators must receive only the permissions required to perform their responsibilities.

## 2.3 Secure by Default

New users, devices, integrations, tenants, and application features must begin with restrictive access.

Permissions must be explicitly granted.

## 2.4 Zero Trust

Do not automatically trust a request because it originates from an internal network or previously authenticated session.

Every sensitive operation must verify identity, authorization, tenant context, and resource scope.

## 2.5 Separation of Duties

Critical operations should support approval and review workflows where required.

For example:

- A billing officer generates invoices.
- An authorized supervisor approves adjustments.
- A payment administrator manages reconciliation.

Actual responsibilities must be configurable.

## 2.6 Fail Securely

If authentication, authorization, tenant resolution, or security validation fails, the operation must be denied.

Never fall back to unrestricted access.

# 3. Security Architecture

AquaSense must apply security controls across the following layers:

```mermaid
flowchart TB
    USER["Users and External Systems"]
    NETWORK["Network Security"]
    AUTH["Authentication - Keycloak"]
    AUTHZ["Authorization - RBAC + ABAC"]
    APP["Spring Boot Application"]
    TENANT["Tenant Isolation"]
    DATA["Protected Data Layer"]
    AUDIT["Audit and Monitoring"]

    USER --> NETWORK
    NETWORK --> AUTH
    AUTH --> AUTHZ
    AUTHZ --> APP
    APP --> TENANT
    TENANT --> DATA

    AUTH --> AUDIT
    AUTHZ --> AUDIT
    APP --> AUDIT
    DATA --> AUDIT
```

Security enforcement must happen in the backend, not only in frontend components.

# 4. Authentication and Identity Security

## 4.1 Keycloak

Keycloak is the proposed identity provider.

It is responsible for:

- User authentication.
- Password management.
- Session management.
- OpenID Connect.
- Multi-factor authentication.
- Identity federation where required.
- Token issuance and validation.
- Account activation and deactivation.

## 4.2 Password Security

Enforce:

- Strong password policies.
- Secure password hashing through the identity provider.
- Protection against brute-force attempts.
- Account recovery verification.
- Session expiration.
- Secure logout.
- Credential rotation when compromise is suspected.

Passwords must never be stored in plaintext or logged.

## 4.3 Multi-Factor Authentication

MFA should be supported for:

- Platform administrators.
- Tenant administrators.
- Users with financial permissions.
- Users with sensitive operational permissions.

The system should support stronger authentication requirements for high-risk operations.

## 4.4 Token Security

Use short-lived access tokens and an appropriate refresh-token policy.

Backend services must validate:

- Token signature.
- Issuer.
- Audience.
- Expiration.
- Required claims.
- Authentication context.

Do not accept expired, malformed, or incorrectly issued tokens.

Do not place passwords, secrets, or unnecessary sensitive information inside JWT claims.

Frequently changing application permissions must be evaluated by the authorization service rather than relying exclusively on long-lived token claims.

## 4.5 Session Security

- Use secure cookies where applicable.
- Apply appropriate SameSite settings.
- Protect against session fixation.
- Revoke sessions when accounts are disabled.
- Support logout and session invalidation.
- Apply idle and absolute session expiration policies.

# 5. Authorization and Access Control

AquaSense must use dynamic Role-Based Access Control (RBAC) combined with Attribute-Based Access Control (ABAC).

## 5.1 RBAC

RBAC defines which actions users may perform.

Example permissions:

```text
customer.read
customer.create
customer.update
customer.delete

device.read
device.register
device.install
device.decommission

metering.read
metering.validate

billing.read
billing.generate
billing.adjust
billing.approve

payment.read
payment.reconcile
payment.refund

organization.manage
user.manage
role.manage
permission.manage
```

These are examples, not a fixed permission catalog.

## 5.2 ABAC

ABAC evaluates contextual attributes.

Possible attributes include:

- Tenant ID.
- Organization ID.
- Organizational descendants.
- Service area.
- User assignment.
- Resource ownership.
- Resource status.
- Data sensitivity.
- Operation type.

Example:

A technician may have permission to update maintenance records but only for work orders assigned to them or within their authorized service area.

## 5.3 Backend Enforcement

Every sensitive backend operation must verify authorization.

Do not rely on:

- Hidden frontend buttons.
- Disabled UI controls.
- Frontend route protection.
- Client-supplied role names.
- Client-supplied tenant identifiers.

Use server-side authorization checks at appropriate API, application-service, and resource-access boundaries.

## 5.4 Permission Management

The system must support:

- Dynamic role creation.
- Permission assignment.
- User-role assignment.
- Organizational scope.
- Permission revocation.
- Permission cache invalidation.
- Authorization audit records.

Permission changes must take effect within a defined and tested time window.

# 6. Multi-Tenant Security

Tenant isolation is one of the highest-priority security requirements.

AquaSense is a multi-tenant SaaS platform. One tenant must never access another tenant's protected information without an explicitly authorized platform-level operation.

## 6.1 Tenant Identification

Tenant context must be derived from a validated authentication and authorization context.

Never trust a client-provided tenant ID without verifying that the authenticated user is authorized to access it.

## 6.2 Database Isolation

All tenant-owned records must have an enforceable tenant ownership relationship.

The selected database strategy must be documented through an Architecture Decision Record.

If shared-schema tenancy is selected:

- Apply tenant filtering consistently.
- Consider PostgreSQL Row-Level Security (RLS).
- Restrict direct database access.
- Establish tenant context safely for each transaction.
- Ensure connection-pool reuse cannot leak tenant context.
- Test all repository and background-job access paths.

Application-level tenant filtering and database-level protection should be evaluated together.

## 6.3 API Isolation

Every tenant-owned API must verify:

1. Authenticated user.
2. Authorized tenant.
3. Organizational scope.
4. Resource ownership.
5. Requested operation permission.

A user must not access another tenant's record by changing an ID in a URL or request body.

## 6.4 Asynchronous Processing

Background jobs, scheduled tasks, events, and message consumers must carry validated tenant context.

A worker must not process a tenant-owned resource without verifying its tenant ownership.

## 6.5 File Isolation

Files must be associated with tenant ownership and access policies.

Object storage must not expose private tenant files through publicly accessible URLs.

Use short-lived, authorized download links where appropriate.

## 6.6 Tenant Isolation Testing

Automated tests must verify that:

- Tenant A cannot read Tenant B's customers.
- Tenant A cannot access Tenant B's meter readings.
- Tenant A cannot view Tenant B's invoices.
- Tenant A cannot download Tenant B's files.
- Tenant A cannot issue commands to Tenant B's devices.
- Background jobs cannot cross tenant boundaries.
- Tenant switching requires explicit authorization.

# 7. Smart Meter and IoT Security

Smart meters are physical devices connected to the platform and must be treated as independent security identities.

## 7.1 Device Identity

Each device must have a unique identity.

Device registration must verify:

- Device identifier.
- Hardware model.
- Provisioning status.
- Assigned tenant.
- Assigned service connection.
- Credential status.
- Supported communication capabilities.

Never authenticate a device using only a publicly known serial number.

## 7.2 Device Authentication

Use per-device credentials or certificates where supported.

Requirements:

- Unique device credentials.
- Secure credential provisioning.
- Credential rotation.
- Credential revocation.
- Secure storage of credentials.
- Device activation and deactivation.
- Protection against device impersonation.

Shared credentials across all devices should be avoided.

## 7.3 MQTT Security

EMQX should be configured with:

- TLS communication.
- Device authentication.
- Topic-level authorization.
- Restricted publishing and subscription permissions.
- Connection limits.
- Rate limiting.
- Credential revocation.
- Connection monitoring.

Devices must only publish and subscribe to authorized topics.

## 7.4 Telemetry Validation

Incoming messages must be validated before being accepted as trusted business data.

Validation should include:

- Device identity.
- Tenant association.
- Payload schema.
- Reading value.
- Timestamp.
- Message identifier.
- Duplicate detection.
- Expected device capabilities.

Invalid messages must be rejected or quarantined and recorded for investigation.

## 7.5 Replay and Duplicate Protection

The telemetry system must prevent repeated messages from producing duplicate readings or financial effects.

Use unique message identifiers, sequence information where available, and idempotent processing.

## 7.6 Device Commands

Remote device commands are security-sensitive operations.

Requirements:

- Permission verification.
- Device ownership verification.
- Supported command validation.
- Command audit records.
- Secure delivery.
- Acknowledgement tracking.
- Timeout and failure handling.
- Protection against replay.

Commands that can affect water supply or physical operations must require explicitly approved workflows and appropriate operational safeguards.

# 8. API Security

All external and internal APIs must follow secure development standards.

## 8.1 Transport Security

Use HTTPS for web APIs and TLS for supported messaging and integration protocols.

Unencrypted production communication is prohibited.

## 8.2 Input Validation

Validate all incoming data.

Examples:

- Request body fields.
- Query parameters.
- Path variables.
- File uploads.
- Device payloads.
- External payment callbacks.

Use strict validation and reject unexpected input.

## 8.3 API Access Control

Every protected endpoint must enforce authorization.

Use endpoint-specific permissions rather than broad access to entire modules.

## 8.4 Rate Limiting

Apply rate limits to:

- Authentication endpoints.
- Password recovery.
- Public APIs.
- Customer-facing APIs.
- Device connections.
- Telemetry ingestion.
- Payment callbacks where appropriate.

Rate limits must consider tenant and device identity.

## 8.5 API Errors

Return consistent errors without exposing:

- Database credentials.
- Internal file paths.
- Stack traces.
- Access tokens.
- SQL queries.
- Sensitive internal implementation details.

## 8.6 CORS and Browser Security

Configure CORS using explicit trusted origins.

Do not allow unrestricted origins with credentials.

Apply suitable browser security headers and content security policies.

## 8.7 Webhook Security

External callbacks must be authenticated and verified.

Use provider-supported signatures, timestamps, replay protection, and idempotency.

Never trust a payment success notification based only on a client-side response.

# 9. Database Security

## 9.1 Database Access

- Use dedicated database accounts.
- Apply least-privilege permissions.
- Separate migration and runtime database credentials.
- Restrict database network access.
- Protect administrative database access.
- Use secure connection settings.

The application must not connect using a PostgreSQL superuser account.

## 9.2 Sensitive Data

Identify and classify sensitive information.

Examples include:

- Customer contact information.
- Authentication information.
- Payment references.
- Device credentials.
- Utility operational records.
- Personal identification information.

Collect only the data necessary for the business purpose.

## 9.3 Encryption

Use encryption:

- In transit for application communication.
- At rest for databases and storage.
- For backups.
- For sensitive credentials and secrets.

Use appropriate key management and access controls.

## 9.4 SQL Injection Protection

Use parameterized queries and safe ORM/database access patterns.

Never construct SQL queries by directly concatenating untrusted user input.

## 9.5 Database Migrations

Database migrations must:

- Be version-controlled.
- Be reviewed.
- Be tested before production.
- Preserve data integrity.
- Avoid destructive changes without an approved migration plan.

Production migration execution must use controlled deployment procedures.

# 10. Financial and Billing Security

Billing and payment records must have strong integrity guarantees.

Requirements:

- Immutable financial transaction history.
- Authorized invoice adjustments.
- Payment verification.
- Idempotent payment processing.
- Reconciliation records.
- Secure refund workflows.
- Audit logging.
- Separation of duties where required.

Never allow a user to directly change a paid invoice or payment amount without an authorized adjustment or reversal process.

Payment provider credentials must be stored in a secrets manager or equivalent protected configuration.

Payment card data should be handled by compliant payment providers wherever possible. AquaSense should avoid storing sensitive card authentication data.

# 11. Frontend Security

Frontend security must complement backend security.

Requirements:

- Secure authentication flow.
- Protected routes.
- Permission-aware navigation.
- Safe token handling.
- Input validation.
- Output escaping.
- Protection against cross-site scripting.
- Protection against cross-site request forgery where applicable.
- Secure file upload handling.
- No exposed secrets in browser code.

Never place private API keys, database credentials, or service secrets in frontend environment variables that are bundled into the browser.

The frontend must not be considered a trusted authorization boundary.

# 12. Mobile Application Security

Flutter applications must follow secure mobile development practices.

Requirements:

- Secure token storage.
- TLS communication.
- Session expiration.
- Secure logout.
- Input validation.
- Device permission control.
- Protection of local sensitive data.
- Secure offline storage.
- Safe synchronization.
- No embedded backend secrets.

Offline data must be synchronized only after server-side authorization and validation.

Mobile applications must not be trusted to calculate final billing amounts or authorize financial operations.

# 13. File and Object Storage Security

Files must be protected against unauthorized access and malicious uploads.

Requirements:

- File type validation.
- File size limits.
- Safe filename handling.
- Malware scanning where appropriate.
- Tenant ownership validation.
- Private object storage.
- Authorized download links.
- Access logging.
- Retention policies.
- Secure deletion according to approved policy.

Never trust a file extension alone to determine file content.

# 14. Secrets Management

All secrets must be kept outside source code.

Examples:

- Database passwords.
- Keycloak client secrets.
- MQTT credentials.
- Payment provider credentials.
- API keys.
- TLS private keys.
- Encryption keys.
- Object storage credentials.

Requirements:

- Use environment-specific secret management.
- Restrict secret access.
- Rotate compromised credentials.
- Avoid logging secrets.
- Never commit `.env` files containing real credentials.
- Use separate credentials for development, staging, and production.
- Audit access to production secrets.

For production, use an appropriate secrets manager or platform-managed secret service.

# 15. Infrastructure and Network Security

## 15.1 Network Segmentation

Separate:

- Public-facing application services.
- Internal backend services.
- Database services.
- IoT infrastructure.
- Administrative management interfaces.
- Monitoring infrastructure.

Only required ports and protocols should be exposed.

## 15.2 Container Security

- Use trusted base images.
- Pin and regularly update dependencies.
- Run containers as non-root where possible.
- Avoid privileged containers.
- Scan images for vulnerabilities.
- Restrict container capabilities.
- Avoid embedding secrets in images.
- Apply resource limits.

## 15.3 Kubernetes Security

Where Kubernetes is used:

- Apply namespace separation.
- Configure RBAC.
- Use network policies.
- Restrict service accounts.
- Protect cluster administration.
- Use secret management.
- Apply pod security controls.
- Monitor cluster activity.

## 15.4 Administrative Access

Production infrastructure access must be restricted to authorized operators.

## 15.5 Application deployment profiles

Production ERP instances must activate Spring profiles `prod` and `oidc`, keep `aquasense.security.dev-users.enabled` false, and use OIDC (Keycloak) for human authentication. The `dev` profile enables HTTP Basic development users for local workstations only.

Database migrations should run under a dedicated migration role when possible (`AQUASENSE_FLYWAY_USER` / `AQUASENSE_FLYWAY_PASSWORD`), separate from the runtime `aquasense_app` role. Do not rely on passwords embedded in historical Flyway migrations; provision and rotate `aquasense_app` using `docs/operations/DATABASE_ROLES.md` and `infrastructure/scripts/postgres/create-aquasense-app-role.sh`.

Payment sandbox callbacks must verify HMAC signatures before business processing and must not seed tenant settings during webhook authentication. The `prod` profile disables sandbox callbacks (`aquasense.payments.sandbox-callbacks.enabled=false`) until a reviewed provider adapter is in place.

Use strong authentication, MFA, controlled network access, and audit logging.

# 16. Logging, Auditing, and Monitoring

## 16.1 Application Logs

Log security-relevant events, including:

- Authentication failures.
- Authorization failures.
- Suspicious access attempts.
- Tenant access violations.
- Device authentication failures.
- Invalid telemetry.
- Payment verification failures.
- Administrative changes.
- Configuration changes.

Do not log passwords, tokens, private keys, or unnecessary personal data.

## 16.2 Audit Logs

Audit records must capture:

- Actor.
- Action.
- Target resource.
- Tenant.
- Timestamp.
- Organizational scope where relevant.
- Result.
- Relevant before-and-after values where appropriate.
- Correlation identifier.

Audit records must be protected against unauthorized alteration.

## 16.3 Monitoring and Alerts

Monitor:

- Repeated failed logins.
- Unusual API traffic.
- Unauthorized tenant access attempts.
- Device authentication failures.
- MQTT connection anomalies.
- Suspicious command activity.
- Unexpected billing adjustments.
- Payment anomalies.
- Privilege changes.
- Infrastructure security events.

Alerts should be routed to responsible operators.

# 17. Data Privacy and Retention

AquaSense must define data classification and retention policies.

Requirements:

- Collect only necessary personal information.
- Restrict access to customer records.
- Define retention periods.
- Protect exported reports.
- Secure backups.
- Define procedures for correcting customer data.
- Establish approved deletion and archival processes.
- Document applicable legal and regulatory obligations.

Data deletion must consider legal retention requirements and financial audit obligations.

Tenant offboarding must include a documented data export, retention, and deletion procedure.

# 18. Backup and Disaster Recovery Security

Backups are sensitive data and must receive the same protection as production databases.

Requirements:

- Automated backups.
- Encryption at rest.
- Restricted backup access.
- Protected backup credentials.
- Defined retention periods.
- Off-site or isolated backup copies.
- Restoration testing.
- Recovery documentation.

Define:

- Recovery Point Objective (RPO).
- Recovery Time Objective (RTO).

A backup is not considered reliable until restoration has been successfully tested.

# 19. Secure Development Lifecycle

Security must be included throughout development.

## Before implementation

- Review requirements.
- Identify sensitive data.
- Identify security boundaries.
- Define authorization requirements.
- Review tenant ownership.
- Identify possible abuse cases.

## During implementation

- Validate all inputs.
- Enforce authorization.
- Follow module boundaries.
- Avoid hardcoded secrets.
- Use safe database access.
- Add security tests.
- Record important security events.

## Before merging

- Run automated tests.
- Run dependency checks.
- Review authorization.
- Review tenant isolation.
- Review logs for sensitive data exposure.
- Review database migrations.
- Perform code review.

## Before production

- Run security testing.
- Review configuration.
- Verify secrets management.
- Verify backup and recovery.
- Verify monitoring and alerting.
- Review external integrations.

# 20. Security Testing Requirements

Every critical module must include security tests.

| Test area | Required verification |
|---|---|
| Authentication | Invalid and expired tokens are rejected |
| Authorization | Users cannot perform unauthorized operations |
| Tenant isolation | Cross-tenant access is denied |
| Organization scope | Users cannot access unauthorized units |
| API security | Invalid and malicious inputs are rejected |
| IoT security | Unauthorized devices cannot publish trusted readings |
| Telemetry | Duplicate and replayed messages are handled safely |
| Billing | Unauthorized invoice modifications are rejected |
| Payments | Invalid and duplicate callbacks are rejected |
| File storage | Unauthorized file access is denied |
| Mobile | Sensitive data is not exposed through insecure local storage |
| Infrastructure | Unnecessary services and ports are not exposed |

Security testing must include both automated tests and periodic manual assessment.

# 21. Security Incident Response

AquaSense must have a documented incident response procedure.

## Incident categories

- Account compromise.
- Unauthorized tenant access.
- Data exposure.
- Device credential compromise.
- Malicious telemetry.
- Unauthorized device commands.
- Payment fraud.
- Database compromise.
- Infrastructure compromise.
- Denial-of-service attacks.

## Response procedure

1. Detect and classify the incident.
2. Notify responsible security personnel.
3. Contain affected accounts, devices, or services.
4. Revoke compromised credentials.
5. Preserve relevant evidence and audit records.
6. Investigate the cause and impact.
7. Restore affected services securely.
8. Notify affected stakeholders according to applicable requirements.
9. Document the incident.
10. Implement corrective actions.

Do not delete logs or evidence during an investigation.

# 22. Security Responsibilities

| Responsibility | Owner |
|---|---|
| Security architecture | Technical lead / architect |
| Application security | Backend and frontend developers |
| Identity and permissions | Identity and backend developers |
| Tenant isolation | Backend and database engineers |
| IoT security | IoT and embedded engineers |
| Infrastructure security | DevOps / platform engineers |
| Security testing | QA and security team |
| Incident response | Designated security and operations team |

Security responsibilities must be explicitly assigned as the team grows.

# 23. Security Compliance and Review

Before production deployment, AquaSense should undergo a formal security review.

The review should cover:

- Application security.
- Tenant isolation.
- Authentication and authorization.
- IoT security.
- Database security.
- Infrastructure configuration.
- Financial integrity.
- Data privacy.
- Backup protection.
- Incident response readiness.

Applicable Ethiopian legal, regulatory, utility-sector, and contractual requirements must be identified and verified before production.

Where appropriate, use recognized security frameworks such as OWASP ASVS, OWASP API Security Top 10, and applicable ISO/IEC 27001 controls as assessment references. Referencing a framework does not by itself establish compliance or certification.

# 24. Security Checklist for Every Feature

Before marking a feature complete, verify:

- [ ] Authentication is required where appropriate.
- [ ] Backend authorization is implemented.
- [ ] Tenant ownership is verified.
- [ ] Organizational scope is enforced.
- [ ] Inputs are validated.
- [ ] Sensitive data is protected.
- [ ] No secrets are exposed.
- [ ] Database access is safe.
- [ ] Audit events are recorded where required.
- [ ] Errors do not expose internal information.
- [ ] Security tests pass.
- [ ] Documentation is updated.

# 25. Final Security Rules

The following rules are mandatory:

1. Never trust client-provided tenant identifiers without server-side validation.
2. Never rely on frontend authorization alone.
3. Never expose one tenant's data to another tenant.
4. Never store plaintext passwords or production secrets in source control.
5. Never accept unverified payment callbacks.
6. Never trust unauthenticated smart meter messages.
7. Never allow unauthorized remote device commands.
8. Never modify financial records without an auditable business operation.
9. Never expose sensitive data through logs or error messages.
10. Never deploy production changes without appropriate review and testing.

**Security is a platform-wide responsibility. Every new module, API, device integration, database operation, and deployment must comply with these standards.**
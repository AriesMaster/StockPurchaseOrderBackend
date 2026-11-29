# Authentication and authorization design

## Implementation checkpoint — 29 November 2026

The active backend branch implements Argon2id credential hashing, signed JWT access tokens validated against persisted sessions, rotating refresh tokens, CSRF protection, login/logout/current-user endpoints, administrator bootstrap and employee provisioning. Administrators can change operational employees’ roles and status. The service revokes affected sessions and protects administrator accounts from role and status changes. Order submissions, decisions and receipt recording persist employee IDs and timestamps. Invitation acceptance, password reset, rate limiting, general security-event auditing and public demo isolation are not implemented.

Backend tests cover credential/session behavior, CSRF and role restrictions. The local 29 November Maven verification passed 132 tests. All four local role workspaces were opened; hosted login and role workflows still need verification.

## Identity and permissions

One role is assigned per account initially. Server-side authorization is authoritative; Angular guards only control navigation.

| Role | Current API permissions |
|---|---|
| ADMIN | Manage employees and catalogues; create/edit/cancel/submit drafts; decide others’ pending orders; record deliveries. |
| PURCHASING_OFFICER | Read catalogues and orders; create/edit/cancel/submit drafts. |
| APPROVER | Read catalogues and orders; approve/reject pending orders submitted by another employee. |
| WAREHOUSE_OFFICER | Read catalogues and orders; record receipts for approved or partially received orders. |

All active roles can read supplier, product, catalogue and purchase-order data. Employee management and catalogue writes are restricted to ADMIN. All roles can read receipt history, inventory and reporting. Reporting is GET-only, requires an active authenticated account, and returns employee counts only to ADMIN. Business state rules apply even to administrators; self-approval/rejection is forbidden.

## Passwords and sessions

Spring Security uses Argon2id with a 16-byte salt, 32-byte output, parallelism 1, 19 MiB memory and 2 iterations. Stored values are encoded hashes. Employee creation requires an initial password; no default public account is provided.

Signed JWT access tokens expire after 15 minutes and sessions last up to seven days. The access tokens identify the account, session and role. Protected requests validate session/account state so logout, deactivation and role changes take effect. Refresh tokens are random, stored as SHA-256 digests and rotated under a session lock. Reuse revokes the session. The refresh cookie is Secure, HttpOnly and SameSite; Angular keeps access tokens in memory. Unsafe requests require a CSRF cookie/header pair.

The login endpoint returns a generic response for invalid credentials. Rate limiting, invitation and password-reset flows, general security-event auditing and isolated demo access are planned.

## Implemented authentication schema

Flyway V2 creates app_user, auth_session, refresh_token and account_token with role constraints and expiry/consumption fields. The schema supports invitation/reset tokens, but those flows are not exposed yet. Row-level security is enabled and direct access is revoked from Supabase client roles.

## Verification and remaining hardening

- 132 backend tests passed locally on 29 November 2026; independent approval and full receipt recording were verified in the local browser.
- CSRF behavior and API role restrictions are covered by backend tests.
- Employee/session behavior has local UI/API verification.
- Secure public demo access and cloud browser login/refresh/logout verification remain pending.

See [API contract](api-contract.md) and [cloud deployment](cloud-deployment.md).

Reporting uses parameterized date inputs and validates the maximum range. CSV export quotes cells and neutralizes formula-like text. These measures do not replace a production security review. Before public demo access, isolate demo records/accounts from privileged administration, review database least privilege and TLS, and assess login rate limiting, secrets and dependency vulnerabilities.

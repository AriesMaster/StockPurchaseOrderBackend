# Public portfolio demo

Keep the existing Netlify, Render and Supabase services. Only enable public access if **all records in the hosted database are fictional and intended to be public**, including existing employee emails and supplier contacts. An administrator can inspect and modify business records and manage ordinary employee accounts. Never enable this on a real/private employee database.

On Render set `STOCKFLOW_DEMO_ENABLED=true` (Spring relaxed binding for stockflow.demo.enabled), then deploy the verified feature/auth-persistence branch. The startup runner creates or restores the four reserved accounts, without deleting business data or changing unrelated accounts. The login screen shows the public details only when GET /api/demo/status reports enabled. Deploy the verified feature/auth-ui branch on Netlify.

All four accounts intentionally share the public password **StockFlowDemo2026!**:

- admin@stockflow-demo.example — Administrator
- buyer@stockflow-demo.example — Purchasing Officer
- approver@stockflow-demo.example — Approver
- warehouse@stockflow-demo.example — Warehouse Officer

Baseline demo identities cannot be created through the employee API, deactivated or assigned a different role. The current application exposes no password-change/reset endpoint. Recruiters can create a fictional employee and test role/status changes on that employee. They can exercise the ordinary purchasing, approval, receiving and reporting workflows. The shared accounts are not private credentials.

## Restore access

Restart the backend with demo access enabled to restore any altered reserved password, role or enabled state. Sessions for repaired identities are revoked. Other accounts and all catalogue, purchase order, receipt and stock data are preserved. This is an owner-operated credential reset, not a database wipe, and no public reset endpoint exists. Multiple recruiters share data; avoid resetting while visitors are actively using it. To restore business data to a baseline, first back up the confirmed fictional dataset and agree on the scope of a separate reset operation.

Disable public access by setting STOCKFLOW_DEMO_ENABLED=false and restarting the backend; new demo sessions, refresh and existing bearer tokens are rejected. For permanent removal/revocation, disable the reserved users and revoke their sessions in the database. Keep ordinary administrator credentials private.

Hosted acceptance: verify every public login, check role/status edits of baseline accounts return 403, create an ordinary sample employee, submit an order as buyer and approve as approver, receive as warehouse, verify stock/report totals. Confirm disable switch before publication. Hosted demo access is live; remaining checks are separate from initial login availability.

## Hosted checkpoint — 29 November 2026

The Render deployment of b24d6cc is live and the Netlify API proxy returned `{"enabled":true}`. Four reserved accounts are active with the expected roles; the owner reports successful login for all four roles and supplied a deployed administrator-directory screenshot. Existing employee/supplier emails inspected use test domains. The original employee accounts and all business data remain in the shared database; a full dataset reset is not implemented. See [engineering evidence](engineering-evidence.md) for reproducible checks.

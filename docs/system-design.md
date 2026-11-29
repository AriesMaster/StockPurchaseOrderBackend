# Stock and Purchase Order System Design

## Implementation checkpoint — 29 November 2026

On 29 November 2026, local Maven verification passed 132 backend tests and the Angular production build and 145 frontend tests passed (277 total at the reporting milestone). All four role workspaces, live dashboard/report totals and full receipt-to-inventory reconciliation were verified locally. Order #4 was received in full (one HDW-002 unit, R65.00 committed and received, R0.00 outstanding). Order #5 was submitted for approval; its R89.99 is excluded from commitments while pending. The subsequent UI refinements passed CI and were visually checked; the homepage/header/footer update also passed CI, but its browser check remains pending. Manual rejection, partial receipts, date filtering, CSV downloads and hosted workflows still require acceptance checks.

## Purpose and scope

StockFlow is being built for a small hardware store that needs to record what it wants to buy, which supplier offers each item, what has arrived, what remains due and how deliveries change stock. The current implementation covers catalogue setup, draft editing and cancellation, approval, receipt recording, inventory tracking and reporting.

## Architecture

| Component | Current responsibility |
|---|---|
| Angular frontend | Authentication and protected workspace; employee, supplier and product directories; supplier catalogue management; purchase orders, approvals, deliveries, inventory and reporting workspaces, with live role-specific dashboards. |
| Spring Boot API | Login/session endpoints; employee and catalogue administration; product/supplier APIs; purchase-order workflow, transactional receipt recording, inventory queries and reporting projections. |
| Spring Data JPA and Hibernate | Map users, products, suppliers, supplier offers and orders to PostgreSQL. |
| Spring JDBC | Execute transactional receipt and inventory SQL using explicit locks and atomic updates; read-only repeatable-read reporting queries. |
| PostgreSQL | Store accounts, catalogues, orders, approvals, receipts, balances and movements. |

## Current purchase-order workflow

1. An administrator creates a product master record with a SKU and name, then adds it to one or more supplier catalogues with a supplier-specific unit price.
2. An administrator or purchasing officer chooses one active supplier. The interface shows only that supplier's active product offers.
3. The user adds one or more products, enters positive whole-number quantities and creates a draft order.
4. The API validates the active supplier, products and offers. It saves the product name and unit price on the order line, so later catalogue changes do not alter the draft.
5. All active roles can list orders, filter by status and view order details.

A purchase order is one request to one supplier. It can have several product lines. A product from one supplier cannot be added to a different supplier's order unless that supplier also has an active catalogue offer for it.

## Approval, receiving and inventory flow

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> CANCELLED
    DRAFT --> PENDING_APPROVAL
    PENDING_APPROVAL --> APPROVED
    PENDING_APPROVAL --> REJECTED
    APPROVED --> PARTIALLY_RECEIVED
    APPROVED --> RECEIVED
    PARTIALLY_RECEIVED --> PARTIALLY_RECEIVED
    PARTIALLY_RECEIVED --> RECEIVED
```

Submission checks active supplier offers and price snapshots. A different authorized employee decides the order. Warehouse staff record received quantities against approved orders. The receiving service locks the order and affected product rows in stable SKU order, validates quantities, and writes the receipt, order status, stock balances and movements in one transaction. Replaying the same receipt key and payload returns the original receipt. Inventory is read-only outside receipt processing.

## Verification and next steps

On 29 November 2026, local Maven verification passed 132 backend tests and the Angular production build and 145 frontend tests passed (277 total at the reporting milestone). All four role workspaces, live dashboard/report totals and full receipt-to-inventory reconciliation were verified locally. Order #4 was received in full (one HDW-002 unit, R65.00 committed and received, R0.00 outstanding). Order #5 was submitted for approval; its R89.99 is excluded from commitments while pending. The subsequent UI refinements passed CI and were visually checked; the homepage/header/footer update also passed CI, but its browser check remains pending. Manual rejection, partial receipts, date filtering, CSV downloads and hosted workflows still require acceptance checks.

Next: manual partial-receipt/rejection and report export/filter acceptance, code quality and architecture review, security hardening, performance and observability, hosted demo acceptance and stable release verification.

## Detailed designs

- [Physical data flow diagram](physical-dfd.md) for the implemented and planned browser/API/database paths.
- [Backend technical specification](technical-specification.md) for current API responsibilities, receipt transactions and reporting behavior.
- [Spring Boot API contract](api-contract.md) for current routes and role rules.
- [Database design and ERD](database-design.md) for migrations V1–V8 and the receipt/inventory schema.
- [Security design](security-design.md) for sessions, CSRF and current endpoint permissions.
- [Angular frontend](https://github.com/AriesMaster/StockPurchaseOrderFrontend/tree/feature/auth-ui)

## Authentication and authorization

Spring Security validates short-lived JWT access tokens against persisted sessions. Refresh tokens rotate through a secure cookie, and unsafe requests require CSRF. The server restricts employee, supplier, product, supplier-catalogue and purchase-order operations by role. See [security design](security-design.md).

## Cloud topology (deployed preview)

Browser → Netlify Angular SPA → HTTPS API proxy → Render Docker Spring Boot → JDBC/TLS → Supabase PostgreSQL.

Render health returned UP and the Netlify CSRF proxy response was verified on 26 November 2026. The reporting milestone passed local automated verification on 29 November; the latest hosted browser workflows remain unverified. See [cloud deployment and operations](cloud-deployment.md).

## Reporting architecture and user experience

Angular ReportingService retrieves aggregates from a dedicated Spring Boot ReportingController/ReportingService. The service uses SQL COUNT, SUM, JOIN and GROUP BY in read-only repeatable-read transactions against existing PostgreSQL tables. No reporting tables or new migrations are necessary. Dashboards tailor visible metrics and quick actions by role; the backend restricts employee counts to administrators. All four roles may read business-wide reports. Current order status and cumulative receipts are not historical as-of snapshots. CSV serialization is client-side with formula-like text neutralized. Public pages describe the implemented workflow; employee access uses assigned or opt-in shared demo accounts.

## Recruiter readiness checkpoint — 29 November 2026

29 November 2026 recruiter checkpoint: backend Maven verification passed 134 tests (zero failures, errors or skips); latest Angular CI passed 150 tests in 24 files and production build. The earlier local frontend screenshot records 148 passing tests before the successful pull. Render and Netlify published backend b24d6cc and frontend 1ab9f57 respectively. Hosted demo status returned enabled=true, four reserved accounts were confirmed active in PostgreSQL, and all four hosted logins were confirmed by the project owner. Full hosted lifecycle, partial receipt, rejection, report exports and security/performance review remain outstanding.

See [engineering evidence](engineering-evidence.md) and [public demo](public-demo.md).

# Stock and Purchase Order System Design

## Implementation checkpoint — 28 November 2026

Local verification on 28 November 2026: Maven clean verify passed 130 backend tests; Angular production build and 141 Vitest tests passed. Local browser verification confirmed draft editing/cancellation, submission and approval by distinct employees, delivery queue and inventory reads. Partial/full receipt posting and rejection still need manual browser verification. Hosted workflows remain unverified.

## Purpose and scope

StockFlow is being built for a small hardware store that needs to record what it wants to buy, which supplier offers each item, what has arrived, what remains due and how deliveries change stock. The current implementation covers catalogue setup, draft editing and cancellation, approval, receipt recording and inventory tracking.

## Architecture

| Component | Current responsibility |
|---|---|
| Angular frontend | Authentication and protected workspace; employee, supplier and product directories; supplier catalogue management; purchase orders, approvals, deliveries and inventory workspaces. |
| Spring Boot API | Login/session endpoints; employee and catalogue administration; product/supplier APIs; purchase-order workflow, transactional receipt recording and inventory queries. |
| Spring Data JPA and Hibernate | Map users, products, suppliers, supplier offers and orders to PostgreSQL. |
| Spring JDBC | Execute transactional receipt and inventory SQL using explicit locks and atomic updates. |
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

Local verification on 28 November 2026: Maven clean verify passed 130 backend tests; Angular production build and 141 Vitest tests passed. Local browser verification confirmed draft editing/cancellation, submission and approval by distinct employees, delivery queue and inventory reads. Partial/full receipt posting and rejection still need manual browser verification. Hosted workflows remain unverified.

Next: manual rejection and receipt verification, reporting/live dashboards, cloud browser verification and demo isolation.

## Detailed designs

- [Physical data flow diagram](physical-dfd.md) for the implemented and planned browser/API/database paths.
- [Backend technical specification](technical-specification.md) for current API responsibilities and future receipt behavior.
- [Spring Boot API contract](api-contract.md) for current routes, role rules and planned endpoints.
- [Database design and ERD](database-design.md) for migrations V1–V8 and the receipt/inventory schema.
- [Security design](security-design.md) for sessions, CSRF and current endpoint permissions.
- [Angular frontend](https://github.com/AriesMaster/StockPurchaseOrderFrontend/tree/feature/auth-ui)

## Authentication and authorization

Spring Security validates short-lived JWT access tokens against persisted sessions. Refresh tokens rotate through a secure cookie, and unsafe requests require CSRF. The server restricts employee, supplier, product, supplier-catalogue and purchase-order operations by role. See [security design](security-design.md).

## Cloud topology (deployed preview)

Browser → Netlify Angular SPA → HTTPS API proxy → Render Docker Spring Boot → JDBC/TLS → Supabase PostgreSQL.

Render health returned UP and the Netlify CSRF proxy response was verified on 26 November 2026. The latest approval and receiving changes passed local automated verification on 28 November; their hosted browser workflows remain unverified. See [cloud deployment and operations](cloud-deployment.md).

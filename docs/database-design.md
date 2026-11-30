# Database design

## Applied schema migrations

Flyway V1–V8 define the current feature-branch schema. All eight migrations passed PostgreSQL integration verification on 29 November; the latest local application reads inventory and reporting data from Supabase.

| Version | Schema change |
|---|---|
| V1 | Initial product, purchase-order, receipt and inventory schema. |
| V2 | app_user, auth_session, refresh_token and account_token authentication tables, role checks, RLS and revoked direct Supabase client grants. |
| V3 | Supplier table. |
| V4 | Product base price, active flag and optimistic-lock version. |
| V5 | Supplier reference on purchase orders and product-name/unit-price snapshots on order lines. |
| V6 | Supplier-to-product catalogue with supplier-specific unit price and active flag. |
| V7 | Approval states, submitter/reviewer FKs and timestamps, rejection reason and audit checks. |
| V8 | Receipt recorder employee FK and history index. |

Applied migration files are immutable; future schema changes need a new Flyway migration.

## Entity relationship diagram

```mermaid
erDiagram
    APP_USER o|--o{ PURCHASE_ORDER : submits
    APP_USER o|--o{ PURCHASE_ORDER : decides
    APP_USER o|--o{ RECEIPT : records
    SUPPLIER ||--o{ PURCHASE_ORDER : supplies
    SUPPLIER ||--o{ SUPPLIER_PRODUCT : offers
    PRODUCT ||--o{ SUPPLIER_PRODUCT : appears_in
    PURCHASE_ORDER ||--|{ PURCHASE_ORDER_LINE : contains
    PRODUCT ||--o{ PURCHASE_ORDER_LINE : ordered_as
    PURCHASE_ORDER ||--o{ RECEIPT : receives
    RECEIPT ||--|{ RECEIPT_LINE : contains
    PURCHASE_ORDER_LINE ||--o{ RECEIPT_LINE : fulfilled_by
    PRODUCT ||--o| INVENTORY_BALANCE : may_have
    RECEIPT_LINE ||--o| STOCK_MOVEMENT : may_produce
```

The product and supplier tables are current master data. supplier_product connects a supplier to each product it offers and stores that supplier's current price. Order lines keep name/price snapshots so a later catalogue edit does not rewrite historical orders. Receipt and inventory tables from V1 are used by the implemented receiving transaction.

## Current tables

| Table | Key | Current fields and constraints |
|---|---|---|
| product | sku | Name, base unit_price, active, optimistic-lock version. SKU is the stable stock-keeping identifier. |
| supplier | id | Name, optional contact name/email/phone/address, active flag and timestamps. |
| supplier_product | id; unique (supplier_id, sku) | Foreign keys to supplier and product, supplier unit_price >= 0, active flag. |
| purchase_order | id | Supplier FK, status, created timestamp, submitter/reviewer FKs and times, rejection reason. |
| purchase_order_line | (purchase_order_id, sku) | Ordered/received quantities, product-name and supplier-price snapshots; positive ordered quantity and nonnegative outstanding quantity. |
| receipt | id | References a purchase order and stores the idempotency key, request fingerprint, receipt time, recorder employee FK and status after receipt. `(purchase_order_id, idempotency_key)` is unique. |
| receipt_line | (receipt_id, sku) | Foreign keys link the receipt and order line on the same order. Stores positive received quantity and the outstanding quantity after receipt. |
| inventory_balance | sku | References the product. `quantity_on_hand` must be non-negative. |
| stock_movement | id | Stores a positive quantity change and timestamp. The unique `(receipt_id, sku)` key allows at most one movement per receipt line. |
| app_user, auth_session, refresh_token, account_token | See V2 | Persistent account, role, session and token records. Invitation/reset token schema exists; those endpoints are not currently exposed. |

The schema enables row-level security on application tables and revokes direct access from Supabase anon, authenticated and PUBLIC roles. Application authorization is still enforced by Spring Security.

## Purchase-order price snapshot example

If Supplier A offers SCREW-BOX for R12.50 and the order requests 20 boxes, the API stores the supplier, product name, quantity and R12.50 unit-price snapshot. The line total is R250.00. Updating Supplier A's catalogue later does not change this draft's saved price. The same SKU can have a different unit price in Supplier B's catalogue.

## Current persistence status

JPA/Hibernate mappings and repositories support users/sessions, products, suppliers, supplier offers and purchase orders. Receiving and inventory services use Spring JDBC for transactional writes and paginated reads.

The receiving service creates one stock movement per receipt line in the same transaction. The unique receipt/SKU constraint prevents duplicate movements. The order-line quantity constraint enforces the upper bound.

See [database operations](database-operations.md), [technical specification](technical-specification.md) and [API contract](api-contract.md).

## Reporting projections

Reporting does not add entities or migrations. Existing purchase_order, purchase_order_line and supplier records supply order counts and historical price snapshots; receipt timestamps supply receipt activity/counts; product and inventory_balance supply current availability. Aggregates run in read-only repeatable-read transactions so each response uses a consistent snapshot. No persisted report tables, financial payments or historical inventory snapshots are included.

The hosted Flyway history screenshot on 29 November confirms versions 1–8 all succeeded. The supplied schema export contains 13 application tables and the Flyway history table. Composite foreign keys remain defined by the original migrations; the simplified ERD is a logical relationship view, not an executable schema. No new migration was needed for demo credential recovery.

## Recruiter readiness checkpoint — 29 November 2026

29 November 2026 recruiter checkpoint: backend Maven verification passed 134 tests (zero failures, errors or skips); latest Angular CI passed 150 tests in 24 files and production build. The earlier local frontend screenshot records 148 passing tests before the successful pull. Render and Netlify published backend b24d6cc and frontend 1ab9f57 respectively. Hosted demo status returned enabled=true, four reserved accounts were confirmed active in PostgreSQL, and all four hosted logins were confirmed by the project owner. Full hosted lifecycle, partial receipt, rejection, report exports and security/performance review remain outstanding.

See [engineering evidence](engineering-evidence.md) and [public demo](public-demo.md).

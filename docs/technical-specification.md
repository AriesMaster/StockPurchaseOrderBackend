# Backend technical specification

## Implementation checkpoint — 28 November 2026

Local verification on 28 November 2026: Maven clean verify passed 130 backend tests; Angular production build and 141 Vitest tests passed. Local browser verification confirmed draft editing/cancellation, submission and approval by distinct employees, delivery queue and inventory reads. Partial/full receipt posting and rejection still need manual browser verification. Hosted workflows remain unverified.

## Purpose and scope

StockFlow helps a small hardware store prepare supplier orders and keep a record of purchasing work. The application manages catalogues, orders, staged deliveries and on-hand stock.

## Implemented behavior

| Area | Current behavior |
|---|---|
| Product catalogue | Administrators create/update products and change active status. All active roles can search and read products. |
| Supplier management | Administrators create/update/deactivate suppliers; active roles can read/search them. |
| Supplier catalogue | Administrators assign a product to a supplier and set that supplier's unit price/status. Active roles can view offers. |
| Draft purchase orders | Admin/purchasing officer creates an order for one active supplier with one or more active offered SKUs and positive quantities. |
| Order read | All active roles can list/filter by status and view order details. |
| Price history | Order lines retain product name and supplier unit price when created or edited. |
| Approval | Separate submitter and reviewer, employee/time audit fields and required rejection reason. |
| Receiving | Record partial/full receipts with idempotency, outstanding-unit checks and atomic stock updates. |
| Inventory | Read searchable balances and paginated movement history. |

## Implemented order lifecycle

| Stage | Rule |
|---|---|
| Draft | Create, edit or cancel; one supplier and 1–100 unique offered SKUs. |
| Submit | Revalidate availability and saved price; transition to PENDING_APPROVAL. |
| Decide | ADMIN/APPROVER other than submitter; APPROVED or REJECTED (mandatory reason). |
| Receive | APPROVED/PARTIALLY_RECEIVED only; positive whole units within outstanding quantity. |
| Complete | RECEIVED when all line quantities are fulfilled. |

## Backend responsibilities

| Component | Responsibility |
|---|---|
| Spring Security | Validate JWT/session and enforce endpoint role rules; require CSRF for unsafe methods. |
| Product, supplier and catalogue controllers/services | Validate and persist master data and supplier offers. |
| Purchase-order controller/service | Manage draft mutations and audited approval transitions; snapshot name and price at save. |
| Domain model | Validate line and lifecycle rules; persistence services enforce API state transitions. |
| JPA/Hibernate and Flyway | Map current entities and apply versioned PostgreSQL schema migrations. |
| Receipt/inventory services | Coordinate receipt, order quantities, stock balance and movements atomically using Spring JDBC. |

## Logical data model

See [database design and ERD](database-design.md). `ProductEntity` and `SupplierEntity` hold master records. `SupplierProduct` holds each offer. `PurchaseOrderEntity` contains `OrderLineSnapshot` values keyed by SKU. The Java `PurchaseOrder` domain model checks the order-line rules.

The initial database schema also defines receipt, receipt-line, inventory-balance and stock-movement tables. ReceivingService uses those tables for transactional receipt writes and InventoryService exposes read queries.

## Draft creation transaction

1. The controller validates the supplier ID, line count and individual quantities. The service constructs a `PurchaseOrder` to check unique SKUs and the domain rules.
2. Inside one transaction, the service locks the selected supplier and checks that it is active.
3. It processes SKUs in stable order, loads the active products and looks up their active offers for that supplier.
4. It writes a draft with the product name and supplier price on each line, then returns the order details and calculates totals from the saved prices.

The request contains only the supplier ID, SKUs and quantities. Price lookup happens on the server.

## Receipt transaction design

1. Canonicalize SKU/quantity pairs and compute a SHA-256 fingerprint.
2. Lock the order and check for a previous receipt with the same key. Return the stored response for identical quantities, or 409 for a different payload.
3. Validate status, order membership and outstanding quantities.
4. Lock products in sorted SKU order and check stock integer limits.
5. Insert receipt and receipt lines, increment order-line received quantities, upsert stock balances, append stock movements and update order status in one transaction.
6. A failure rolls back all changes. A timeout retry can reuse the same client key.

Angular retains an uncertain receipt in session storage and retries the original key and payload. This is not a guarantee against deliberate duplicate entries using a different key. No manual stock adjustments or issues exist yet.

## Verification

Local verification on 28 November 2026: Maven clean verify passed 130 backend tests; Angular production build and 141 Vitest tests passed. Local browser verification confirmed draft editing/cancellation, submission and approval by distinct employees, delivery queue and inventory reads. Partial/full receipt posting and rejection still need manual browser verification. Hosted workflows remain unverified.

See [API contract](api-contract.md) and [database operations](database-operations.md).

# Physical data flow diagram

## Implemented flows

```mermaid
flowchart LR
    Staff[Administrator and staff] -->|Form input| UI[Angular workspace]
    UI -->|HTTPS JSON + Bearer + CSRF| Sec[Spring Security and API]
    Sec -->|Authorized requests| Svc[Transactional services, JPA and JDBC]
    Svc -->|SQL reads/writes| DB[(Supabase PostgreSQL)]
    DB -->|Rows and snapshots| Svc
    Svc -->|JSON responses/errors| UI
    UI -->|Status, records and order totals| Staff
```

Current flows include authentication/session management, employee administration, supplier and product maintenance, supplier-specific product offers, and draft creation/edit/cancellation, approval, delivery receipts and inventory.

- ADMIN manages employees, suppliers, products and supplier offers.
- All active roles can read suppliers, products, offers and purchase orders.
- ADMIN and PURCHASING_OFFICER can create/edit/cancel/submit drafts.
- ADMIN and APPROVER decide other employees’ pending orders.
- ADMIN and WAREHOUSE_OFFICER record receipts; all active roles read inventory/history.
- A new draft references one supplier and saves product names and prices from that supplier's active catalogue.

## Draft-order data flow

1. An administrator sets up products and assigns them to supplier catalogues with current unit prices.
2. A purchasing user chooses one supplier, then adds one or more active products from that supplier's catalogue with quantities.
3. Angular requests CSRF then posts the draft to POST /api/purchase-orders.
4. Spring Security validates token/session, role and CSRF. The service validates supplier/product/offer state, snapshots product names and prices, and commits the draft through JPA.
5. The API returns JSON with supplier name, order status, line quantities, unit prices, line totals and order total. Angular displays the draft in the order directory and details view.

## Receipt and inventory data flow

After a separate authorized employee approves a submitted order, the following implemented receiving flow becomes available:

```mermaid
flowchart TB
    Warehouse[Warehouse officer] -->|Received quantities| UI[Angular workspace]
    UI -->|HTTPS JSON + receipt idempotency key| API[Spring Boot receipt API]
    API -->|Transaction: receipt, order, balance, movement| DB[(PostgreSQL)]
    DB -->|Committed result| API
    API -->|Receipt and outstanding quantities| UI
```

A receipt updates order quantities, inventory balances and stock movements atomically. Identical-key retries return the original receipt without counting stock twice. The UI retrieves refreshed order details and paginated history.

## Cloud topology

Browser → Netlify Angular SPA → HTTPS API proxy → Render Docker Spring Boot → JDBC/TLS → Supabase PostgreSQL.

Backend health and the Netlify CSRF response were verified on 26 November 2026. On 28 November both local builds passed. A hosted walkthrough of the latest workflows remains pending.

[System design](system-design.md) · [API contract](api-contract.md)

# StockFlow API contract

**Current implementation: feature/auth-persistence, 29 November 2026.** Business requests use JSON. Protected API calls require a Bearer access token. Unsafe methods, including login and business mutations, require a CSRF token. The Angular app calls the API through the same-origin /api/* proxy.

## Authentication

| Method and path | Access | Purpose | Success |
|---|---|---|---|
| `GET /api/auth/csrf` | Public | Set/return the CSRF cookie used by subsequent unsafe requests. | 204 |
| `POST /api/auth/login` | Public + CSRF | Validate credentials and create a session. | 200 |
| `POST /api/auth/refresh` | Refresh cookie + CSRF | Rotate the refresh token and return a new access token. | 200 |
| `POST /api/auth/logout` | Refresh cookie + CSRF | Revoke the session and clear the cookie. | 204 |
| `GET /api/auth/me` | Authenticated | Return the current user and role. | 200 |

Invitation acceptance, password reset, public registration and self-service account creation are not currently exposed.

`GET /api/demo/status` is public, returns HTTP 200 with `{ "enabled": true|false }`, and uses `Cache-Control: no-store`. The frontend shows the four public demo credentials only when enabled. Ordinary login/CSRF/session flow remains unchanged. Reserved identities cannot be created through employee provisioning or reassigned/deactivated (403). The startup provisioner restores their credentials when needed; there is no public reset endpoint.

## Employee administration

All employee endpoints require ADMIN.

| Method and path | Purpose | Success |
|---|---|---|
| `GET /api/employees?page=0&size=20` | Paginated employee directory | 200 |
| `GET /api/employees/{id}` | Employee details | 200 |
| `POST /api/employees` | Create an employee account | 201 |
| `PATCH /api/employees/{id}/role` | Change a role | 200 |
| `PATCH /api/employees/{id}/status` | Enable or disable an account | 200 |

## Suppliers and supplier catalogues

All active roles can read suppliers and their catalogues. Only `ADMIN` can change them. Supplier requests accept `name` (required, up to 150 characters), `contactName`, `email`, `phone` and `address`. The optional `active` query parameter filters the supplier directory.

| Method and path | Purpose | Success |
|---|---|---|
| `GET /api/suppliers?page=0&size=20&search={text}&active=true` | Search/paginate suppliers | 200 |
| `GET /api/suppliers/{id}` | Supplier details | 200 |
| `POST /api/suppliers` | Create a supplier | 201 |
| `PUT /api/suppliers/{id}` | Update supplier details | 200 |
| `PATCH /api/suppliers/{id}/status` | Activate/deactivate a supplier | 200 |
| `GET /api/suppliers/{id}/products?available=true&search={text}&page=0&size=10` | List the supplier's product offers | 200 |
| `PUT /api/suppliers/{id}/products/{sku}` | Create/update an offer's price and active status | 200 |

A catalogue response contains the SKU, product name, supplier unit price, offer status and product status. An offer requires a non-negative price with up to two decimals. `available=true` returns offers where the supplier, product and offer are all active. Use `available=false` to include inactive entries. The update body is, for example, `{"unitPrice":12.50,"active":true}`.

## Products

All active roles can read products. Only ADMIN can create or change products.

| Method and path | Purpose | Success |
|---|---|---|
| `GET /api/products?page=0&size=20&search={text}&active=true` | Search/paginate products | 200 |
| `GET /api/products/{sku}` | Product details | 200 |
| `POST /api/products` | Create a SKU, name and base unit price | 201 |
| `PUT /api/products/{sku}` | Update name and base price | 200 |
| `PATCH /api/products/{sku}/status` | Activate/deactivate a product | 200 |

The product base price is separate from each supplier's catalogue price. The SKU uses letters, digits, dots, underscores or hyphens and is immutable after creation.

## Purchase orders

All active roles can list and read orders. ADMIN and PURCHASING_OFFICER can create, edit, cancel and submit draft orders. ADMIN and APPROVER can decide orders submitted by someone else. List pagination defaults to page 0 and size 20; size is limited to 100. The optional status filter accepts DRAFT, PENDING_APPROVAL, APPROVED, REJECTED, PARTIALLY_RECEIVED, RECEIVED or CANCELLED.

| Method and path | Purpose | Success |
|---|---|---|
| `GET /api/purchase-orders?page=0&size=20&status=DRAFT` | List/filter orders | 200 |
| `GET /api/purchase-orders/{id}` | Order details | 200 |
| `POST /api/purchase-orders` | Create a draft order | 201 |
| `PUT /api/purchase-orders/{id}` | Replace draft lines (same supplier), using create request | 200 |
| `PATCH /api/purchase-orders/{id}/cancel` | Cancel a draft | 200 |
| `PATCH /api/purchase-orders/{id}/submit` | Validate catalogue and submit draft | 200 |
| `PATCH /api/purchase-orders/{id}/approve` | Approve pending order | 200 |
| `PATCH /api/purchase-orders/{id}/reject` | Reject pending order, body `{"reason":"Budget exceeded"}` | 200 |

Example request:

```json
{
  "supplierId": 3,
  "lines": [
    { "sku": "SCREW-BOX", "orderedQuantity": 20 },
    { "sku": "PAINT-20L", "orderedQuantity": 4 }
  ]
}
```

The request requires one positive `supplierId`, 1–100 lines with distinct SKUs, a nonblank SKU (maximum 80 characters) and a positive whole-number quantity for each line. The server rejects an inactive/missing supplier, unknown/inactive product or product without an active offer in that supplier's catalogue. The client cannot set the order-line prices. The server saves the current product name and supplier unit price and calculates line totals and the order total. The response includes `id`, `supplierId`, `supplierName`, `status`, `createdAt`, `lines` and `total`. Each line includes `sku`, `productName`, `unitPrice`, `orderedQuantity`, `receivedQuantity`, `outstandingQuantity` and `lineTotal`. New drafts have zero received and the full ordered quantity outstanding. Responses also include nullable `submittedBy`, `submittedAt`, `decidedBy`, `decidedAt`, and `rejectionReason`. Submission checks current offer availability and rejects changed prices until the draft is edited and saved. Rejection requires a nonblank reason of at most 1000 characters. Self-approval/rejection is forbidden; pending orders cannot be edited or cancelled.

## Common errors

| Status | Meaning |
|---|---|
| 400 | Invalid input, pagination or query |
| 401 | Missing or invalid authentication |
| 403 | Insufficient role or missing/invalid CSRF token on a write |
| 404 | Requested employee, supplier, product or order does not exist |
| 409 | Duplicate/conflicting state, such as an inactive supplier, product or offer |
| 422 | A purchase order references a supplier, SKU or supplier offer that cannot be used |

Responses use Spring's API error/problem response format. Exact error details depend on the endpoint.

## Receiving and inventory

| Method and path | Access | Purpose |
|---|---|---|
| `POST /api/purchase-orders/{id}/receipts` | ADMIN, WAREHOUSE_OFFICER + CSRF | Record receipt; returns 200 |
| `GET /api/purchase-orders/{id}/receipts?page=0&size=10` | All roles | Paginated receipt history |
| `GET /api/inventory?page=0&size=10&search=HDW` | All roles | Product balances including zero-stock products |
| `GET /api/inventory/{sku}/movements?page=0&size=10` | All roles | Paginated movement history |

Example receipt request (the idempotency key is in the JSON body):

```json
{"idempotencyKey":"unique-client-generated-key","lines":[{"sku":"HDW-002","quantity":5}]}
```

A receipt accepts 1–100 distinct SKUs, positive integer quantities and a nonblank key up to 100 characters. The order must be approved or partially received. Each quantity must not exceed outstanding units. The response includes id, purchaseOrderId, recordedBy, recordedAt, orderStatusAfter, and lines with sku, quantity and outstandingQuantityAfter. An identical key and canonical SKU/quantity payload returns the original receipt; a different payload with that key returns 409. The transaction updates receipt, order lines, order status, inventory balance and stock movements together.

Inventory rows include sku, productName, active and quantityOnHand. Movement rows include id, receiptId, purchaseOrderId, quantityChange, recordedAt and recordedBy. All lists return content, number, size, totalElements and totalPages. No stock issue or manual-adjustment endpoints are exposed.

## Reporting

Both endpoints require an authenticated active role and return 200 JSON. They do not mutate records.

| Method and path | Purpose |
|---|---|
| `GET /api/reporting/dashboard` | All-time order counts, active products, stock totals and recent activity |
| `GET /api/reporting/procurement?from=2026-11-01&to=2026-11-29` | Date-filtered procurement and supplier totals |

Dashboard fields: orders, drafts, approvals (pending), approved (awaiting first receipt), rejected, deliveries (approved plus partially received), partial, completed, inventory (active products), unitsOnHand (all balance units), outOfStock (active products with zero balance), receipts, employees (ADMIN only; otherwise null), committedValue, statuses (status/count pairs) and activity (type, orderId, supplierName, occurredAt, employeeId). Activity includes up to ten recent submissions, decisions and receipts; older receipts may have a null actor.

Procurement fields: from, to, orders, deliveries, outstandingUnits, committedValue, receivedValue, outstandingValue, receiptsInPeriod, statuses and suppliers. Each supplier row contains supplierId, supplierName, orders and the three monetary totals. Dates are ISO local dates, inclusive in Africa/Johannesburg; the default is the last 30 days ending today, or 30 days ending the supplied end date. Ranges must be ordered, within 2000–2100, and at most 366 days inclusive (invalid ranges return 400). Orders are selected by creation date with current status and cumulative received quantities; receipt count is selected by actual receipt timestamp. Committed values include approved, partially received and received orders only. Values use saved line prices, not payments or invoices. CSV export is generated in Angular from the returned report, not a separate endpoint.

## Recruiter readiness checkpoint — 29 November 2026

29 November 2026 recruiter checkpoint: backend Maven verification passed 134 tests (zero failures, errors or skips); latest Angular CI passed 150 tests in 24 files and production build. The earlier local frontend screenshot records 148 passing tests before the successful pull. Render and Netlify published backend b24d6cc and frontend 1ab9f57 respectively. Hosted demo status returned enabled=true, four reserved accounts were confirmed active in PostgreSQL, and all four hosted logins were confirmed by the project owner. Full hosted lifecycle, partial receipt, rejection, report exports and security/performance review remain outstanding.

See [engineering evidence](engineering-evidence.md) and [public demo](public-demo.md).

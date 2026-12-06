# StockFlow — Backend

StockFlow’s Java 21 and Spring Boot API manages a hardware store’s procurement lifecycle: supplier catalogues, purchase orders, approval, delivery receipts, inventory and live reporting. Each order records one supplier and the agreed price of every item.

This guide describes the `main` branch, the stable production branch.

[Portfolio case study](https://thabo.netlify.app/stockflow.html) · [Live demo](https://stockflow-management.netlify.app/) · [API health](https://stockflow-backend-5cke.onrender.com/actuator/health) · [Angular workspace](https://github.com/AriesMaster/StockPurchaseOrderFrontend/tree/main)

## Procurement workflow

A product has a SKU and a base price. Each supplier can offer the same product at a different price. An administrator links the product to a supplier in `supplier_product` and sets its purchasing price. For example, 20 boxes at R12.50 each gives a draft line worth **R250.00**.

A draft accepts one active supplier and 1–100 distinct SKUs with positive whole quantities. The API checks each product and offer, reads the price from that supplier’s catalogue and stores the product name and price on the order line. Later catalogue edits leave the saved total intact. Draft creation has no effect on inventory. Drafts can be edited or cancelled, then submitted for approval. An authorized reviewer other than the submitter approves or rejects the order. Approved orders accept partial or full deliveries; receipt recording updates stock and appends movements atomically.

![StockFlow procurement lifecycle](docs/diagrams/procurement-lifecycle.svg)

## Implemented API

| Resource | Operations | Permissions |
|---|---|---|
| `/api/auth` | CSRF, login, refresh, logout and current user | JWT access tokens, sessions and rotating refresh cookies |
| `/api/employees` | Create, list, read, change role or enabled status | Administrator |
| `/api/suppliers`, `/api/products` | List, search, read, create, edit, activate or deactivate | All active roles read. Administrator writes. |
| `/api/suppliers/{id}/products` | Read offers, assign an SKU or change its price and availability | All active roles read. Administrator writes. |
| `/api/purchase-orders` | Create/edit/cancel drafts; submit, approve or reject; list and view orders | All roles read; ADMIN/PURCHASING_OFFICER write drafts and submit; ADMIN/APPROVER decide another employee’s submission. |
| `/api/purchase-orders/{id}/receipts` | Record deliveries; paginated receipt history | All roles read; ADMIN/WAREHOUSE_OFFICER record. |
| `/api/inventory` and `/api/inventory/{sku}/movements` | Search stock balances and movement history | All active roles read. |
| `/api/reporting/dashboard`, `/api/reporting/procurement` | Live metrics, status counts, activity and date-filtered supplier commitments | All active roles read; employee count is ADMIN-only. |

The four roles are `ADMIN`, `PURCHASING_OFFICER`, `APPROVER` and `WAREHOUSE_OFFICER`. Passwords use Argon2id. Spring Security validates token and session state and checks CSRF on writes. Employee role and status changes revoke affected sessions. [API contract](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/main/docs/api-contract.md) · [Security design](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/main/docs/security-design.md)

## Getting started

Use JDK 21 and the Maven wrapper. For a local application run, set `STOCKFLOW_DB_URL`, `STOCKFLOW_DB_USERNAME`, `STOCKFLOW_DB_PASSWORD` and `STOCKFLOW_JWT_SECRET_BASE64`. The signing key is Base64-encoded and must decode to at least 32 bytes. The test suite uses isolated H2 and Docker-backed PostgreSQL 17. Start Docker before running Maven verification. [Database setup](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/main/docs/database-operations.md)

```powershell
git clone https://github.com/AriesMaster/StockPurchaseOrderBackend.git
cd StockPurchaseOrderBackend
git switch main
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

On Linux or macOS, use `./mvnw`. The local health endpoint is `http://localhost:8080/actuator/health`. The cloud profile disables public OpenAPI. See the [documented routes and payloads](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/main/docs/api-contract.md).

## Repository structure

```text
src/main/java/com/stockpurchaseorder/backend/
├── auth/             # Credentials, sessions and employees
├── common/           # Paging and error responses
├── product/          # Product directory
├── supplier/         # Suppliers and supplier-specific offers
├── purchaseorder/    # Drafts, approval workflow, DTOs and controller
├── receiving/        # Transactional receipts, inventory and movement queries
└── reporting/        # Read-only dashboard and procurement projections
src/main/resources/db/migration/  # Flyway V1–V8
src/test/                        # JUnit, MockMvc and PostgreSQL integration tests
docs/                            # Design, API contract, ERD and operations
```

## Verification and next work

On 29 November 2026, local Maven verification passed 132 backend tests and the Angular production build and 145 frontend tests passed (277 total at the reporting milestone). All four role workspaces, live dashboard/report totals and full receipt-to-inventory reconciliation were verified locally. Order #4 was received in full (one HDW-002 unit, R65.00 committed and received, R0.00 outstanding). Order #5 was submitted for approval; its R89.99 is excluded from commitments while pending. The subsequent UI refinements passed CI and were visually checked; the homepage/header/footer update also passed CI, but its browser check remains pending. Manual rejection, partial receipts, date filtering, CSV downloads and hosted workflows still require acceptance checks.

Backend CI: [receiving implementation](https://github.com/AriesMaster/StockPurchaseOrderBackend/actions/runs/46152902003). Receipt integration tests cover PostgreSQL persistence, over-receipt rejection, atomic stock updates, concurrent duplicate retries and authorization. Reporting uses read-only repeatable-read transactions, SQL aggregation and saved order-line prices. [Reporting CI](https://github.com/AriesMaster/StockPurchaseOrderBackend/actions/runs/46256330536). Next: architecture/refactoring, security, performance and observability, public demo acceptance and stable release verification.

## Cloud deployment and containerization

GitHub Actions runs Maven verification. A multi-stage Dockerfile builds the JAR with JDK 21 and runs it with a non-root Java 21 runtime on Render. Netlify serves Angular and proxies API traffic to Render. Spring Data JPA and Hibernate connect the API to Supabase PostgreSQL, with Flyway managing the schema. Local Docker Desktop uses WSL 2 on Windows.

Render uses `SPRING_PROFILES_ACTIVE=cloud`, its provided `PORT`, and the database and signing-key variables above. On 30 November 2026 both repositories were merged into `main` after successful CI. Render was switched to `main`, its health endpoint returned `UP`, and live application access was confirmed. The deployed Render commit and complete hosted business-workflow verification remain outstanding. [Cloud deployment](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/main/docs/cloud-deployment.md)

## Documentation

- [Security design](docs/security-design.md)
- [System design](docs/system-design.md)
- [Technical specification](docs/technical-specification.md)
- [API contract](docs/api-contract.md)
- [Database design and ERD](docs/database-design.md)
- [Database setup and operations](docs/database-operations.md)
- [Physical DFD](docs/physical-dfd.md)
- [Angular frontend](https://github.com/AriesMaster/StockPurchaseOrderFrontend/tree/main)

See [LICENSE](LICENSE).

## Public portfolio demo (opt-in)

[Demo access and credential restoration](docs/public-demo.md). Disabled by default; enable only on a wholly fictional hosted dataset.

## Recruiter readiness checkpoint — 29 November 2026

29 November 2026 recruiter checkpoint: backend Maven verification passed 134 tests (zero failures, errors or skips); latest Angular CI passed 150 tests in 24 files and production build. The earlier local frontend screenshot records 148 passing tests before the successful pull. Render and Netlify published backend b24d6cc and frontend 1ab9f57 respectively. Hosted demo status returned enabled=true, four reserved accounts were confirmed active in PostgreSQL, and all four hosted logins were confirmed by the project owner. Full hosted lifecycle, partial receipt, rejection, report exports and security/performance review remain outstanding.

See [engineering evidence](docs/engineering-evidence.md) and [public demo](docs/public-demo.md).

## Production engineering release — 3 December 2026

Both frontend and backend are live on Netlify and Render after reviewed squash merges and passing post-merge CI. Public homepage, mobile login, demo availability and same-origin API proxy checks passed; backend health returned UP. The post-release authenticated browser run timed out; all four demo roles and cross-role access still need individual verification. Earlier owner-confirmed login results are historical, not new regression results.

- [Backend PR #11](https://github.com/AriesMaster/StockPurchaseOrderBackend/pull/11) · [CI](https://github.com/AriesMaster/StockPurchaseOrderBackend/actions/runs/47128304630).
- [Frontend PR #11](https://github.com/AriesMaster/StockPurchaseOrderFrontend/pull/11) · [CI](https://github.com/AriesMaster/StockPurchaseOrderFrontend/actions/runs/47129631168).
- Receipt history: batched paginated header/line query replaces per-receipt reads; theoretical statement count for 100 receipts falls from 203 to 3, not measured latency. Regression coverage includes timestamp ties and multiline receipts.
- Angular: separated directory templates and SCSS, shared styles, latest-request cancellation and four regression cases.
- Remaining: authenticated receipt/history and role verification, catalogue styling dependency, stable API error codes, authorization matrix and demo isolation review. Production business mutation tests were deliberately deferred.

[Live application](https://stockflow-management.netlify.app/) · [Case study](https://thabo.netlify.app/stockflow.html) · [Receipt optimization](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/main/docs/receipt-history-optimization.md) · [Frontend technical debt](https://github.com/AriesMaster/StockPurchaseOrderFrontend/blob/main/docs/technical-debt-review-2026-12-03.md)

# StockFlow — Backend

StockFlow’s Java 21 and Spring Boot API manages a hardware store’s procurement lifecycle: supplier catalogues, purchase orders, approval, delivery receipts and inventory. Each order records one supplier and the agreed price of every item.

This guide describes the `feature/auth-persistence` branch.

[Portfolio case study](https://thabo.netlify.app/stockflow.html) · [Development preview](https://stockflow-management.netlify.app/) · [API health](https://stockflow-backend-5cke.onrender.com/actuator/health) · [Angular workspace](https://github.com/AriesMaster/StockPurchaseOrderFrontend/tree/feature/auth-ui)

## Procurement workflow

A product has a SKU and a base price. Each supplier can offer the same product at a different price. An administrator links the product to a supplier in `supplier_product` and sets its purchasing price. For example, 20 boxes at R12.50 each gives a draft line worth **R250.00**.

A draft accepts one active supplier and 1–100 distinct SKUs with positive whole quantities. The API checks each product and offer, reads the price from that supplier’s catalogue and stores the product name and price on the order line. Later catalogue edits leave the saved total intact. Draft creation has no effect on inventory. Drafts can be edited or cancelled, then submitted for approval. An authorized reviewer other than the submitter approves or rejects the order. Approved orders accept partial or full deliveries; receipt recording updates stock and appends movements atomically.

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

The four roles are `ADMIN`, `PURCHASING_OFFICER`, `APPROVER` and `WAREHOUSE_OFFICER`. Passwords use Argon2id. Spring Security validates token and session state and checks CSRF on writes. Employee role and status changes revoke affected sessions. [API contract](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/feature/auth-persistence/docs/api-contract.md) · [Security design](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/feature/auth-persistence/docs/security-design.md)

## Getting started

Use JDK 21 and the Maven wrapper. For a local application run, set `STOCKFLOW_DB_URL`, `STOCKFLOW_DB_USERNAME`, `STOCKFLOW_DB_PASSWORD` and `STOCKFLOW_JWT_SECRET_BASE64`. The signing key is Base64-encoded and must decode to at least 32 bytes. The test suite uses isolated H2 and Docker-backed PostgreSQL 17. Start Docker before running Maven verification. [Database setup](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/feature/auth-persistence/docs/database-operations.md)

```powershell
git clone https://github.com/AriesMaster/StockPurchaseOrderBackend.git
cd StockPurchaseOrderBackend
git switch feature/auth-persistence
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

On Linux or macOS, use `./mvnw`. The local health endpoint is `http://localhost:8080/actuator/health`. The cloud profile disables public OpenAPI. See the [documented routes and payloads](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/feature/auth-persistence/docs/api-contract.md).

## Repository structure

```text
src/main/java/com/stockpurchaseorder/backend/
├── auth/             # Credentials, sessions and employees
├── common/           # Paging and error responses
├── product/          # Product directory
├── supplier/         # Suppliers and supplier-specific offers
├── purchaseorder/    # Drafts, approval workflow, DTOs and controller
└── receiving/        # Transactional receipts, inventory and movement queries
src/main/resources/db/migration/  # Flyway V1–V8
src/test/                        # JUnit, MockMvc and PostgreSQL integration tests
docs/                            # Design, API contract, ERD and operations
```

## Verification and next work

Local verification on 28 November 2026: Maven clean verify passed 130 backend tests; Angular production build and 141 Vitest tests passed. Local browser verification confirmed draft editing/cancellation, submission and approval by distinct employees, delivery queue and inventory reads. Partial/full receipt posting and rejection still need manual browser verification. Hosted workflows remain unverified.

Backend CI: [receiving implementation](https://github.com/AriesMaster/StockPurchaseOrderBackend/actions/runs/46152902003). Receipt integration tests cover PostgreSQL persistence, over-receipt rejection, atomic stock updates, concurrent duplicate retries and authorization. Reporting and live metrics remain planned.

## Cloud deployment and containerization

GitHub Actions runs Maven verification. A multi-stage Dockerfile builds the JAR with JDK 21 and runs it with a non-root Java 21 runtime on Render. Netlify serves Angular and proxies API traffic to Render. Spring Data JPA and Hibernate connect the API to Supabase PostgreSQL, with Flyway managing the schema. Local Docker Desktop uses WSL 2 on Windows.

Render uses `SPRING_PROFILES_ACTIVE=cloud`, its provided `PORT`, and the database and signing-key variables above. The published API returned `UP` and the Netlify CSRF proxy responded on 26 November 2026. The newest approval, delivery and inventory workflows still need a hosted browser check. [Cloud deployment](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/feature/auth-persistence/docs/cloud-deployment.md)

## Documentation

- [Security design](docs/security-design.md)
- [System design](docs/system-design.md)
- [Technical specification](docs/technical-specification.md)
- [API contract](docs/api-contract.md)
- [Database design and ERD](docs/database-design.md)
- [Database setup and operations](docs/database-operations.md)
- [Physical DFD](docs/physical-dfd.md)
- [Angular frontend](https://github.com/AriesMaster/StockPurchaseOrderFrontend/tree/feature/auth-ui)

See [LICENSE](LICENSE).

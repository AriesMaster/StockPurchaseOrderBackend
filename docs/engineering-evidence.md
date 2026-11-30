# Engineering evidence — 29 November 2026

## Verified checkpoint

| Evidence | Result | Source |
|---|---|---|
| Backend Maven verify | 134 passed; 0 failures/errors/skips; JAR packaged | Local screenshot and [Java CI](https://github.com/AriesMaster/StockPurchaseOrderBackend/actions/runs/46280402993) |
| Frontend earlier local test run | 148 passed across 24 files | Local screenshot, before successful pull |
| Frontend latest CI | 150 passed across 24 files; build succeeds | [Angular CI](https://github.com/AriesMaster/StockPurchaseOrderFrontend/actions/runs/46284427776) |
| Local production build | 317.81 kB initial raw; 86.18 kB estimated transfer; lazy chunks | Latest build screenshot; no style warnings in final output |
| Backend CI | b24d6cc, successful in 56 seconds, 2 artifacts | [CI run](https://github.com/AriesMaster/StockPurchaseOrderBackend/actions/runs/46280402993) |
| Frontend CI | 1ab9f57, successful in 31 seconds, 1 artifact | [CI run](https://github.com/AriesMaster/StockPurchaseOrderFrontend/actions/runs/46284427776) |
| Database | Flyway V1–V8 successful in hosted PostgreSQL; 13 business/auth tables plus history | Flyway history screenshot, schema export and versioned migrations |
| Docker | Local backend and PostgreSQL image, running Ryuk cleanup | Docker screenshots; not a capture of running PostgreSQL |
| Deployment | Render b24d6cc live; Netlify 1ab9f57 published | Supplied deployment screenshots |
| Public demo | Four active protected accounts; owner confirmed all four logins | [Live login](https://stockflow-management.netlify.app/login), [status](https://stockflow-management.netlify.app/api/demo/status) |

Latest CI total: 284 tests (134 backend + 150 frontend). Local screenshot total: 282 (134 + 148), different revisions. Do not present this as coverage or a hosted end-to-end result.

## Recruiter walkthrough

1. Open the [live login](https://stockflow-management.netlify.app/login) and choose the Purchasing Officer demo credentials.
2. Create and submit a sample purchase order using an active supplier catalogue.
3. Sign out, log in as Approver and decide another employee's order.
4. Sign in as Warehouse Officer to record a delivery, inspect inventory movements and outstanding units.
5. Sign in as Administrator to manage sample employees and catalogues. Shared demo identities are intentionally protected; create a fictional employee to test role and status edits.
6. Inspect date-filtered procurement reports and export CSVs.

This is a suggested walkthrough, not a claim of complete hosted acceptance. Use fictional data only. Shared records persist across visits. The credential restoration mechanism is not a full dataset reset.

## Remaining

Hosted end-to-end acceptance (including rejection, partial receipts, report exports), screenshot gallery application views, code quality/architecture, security review, performance and observability. Screenshot assets have been prepared separately for the portfolio; links above provide direct reproducible evidence without relying on images.

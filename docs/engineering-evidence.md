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

## Production engineering release — 3 December 2026

Both frontend and backend are live on Netlify and Render after reviewed squash merges and passing post-merge CI. Public homepage, mobile login, demo availability and same-origin API proxy checks passed; backend health returned UP. The post-release authenticated browser run timed out; all four demo roles and cross-role access still need individual verification. Earlier owner-confirmed login results are historical, not new regression results.

- [Backend PR #11](https://github.com/AriesMaster/StockPurchaseOrderBackend/pull/11) · [CI](https://github.com/AriesMaster/StockPurchaseOrderBackend/actions/runs/47128304630).
- [Frontend PR #11](https://github.com/AriesMaster/StockPurchaseOrderFrontend/pull/11) · [CI](https://github.com/AriesMaster/StockPurchaseOrderFrontend/actions/runs/47129631168).
- Receipt history: batched paginated header/line query replaces per-receipt reads; theoretical statement count for 100 receipts falls from 203 to 3, not measured latency. Regression coverage includes timestamp ties and multiline receipts.
- Angular: separated directory templates and SCSS, shared styles, latest-request cancellation and four regression cases.
- Remaining: authenticated receipt/history and role verification, catalogue styling dependency, stable API error codes, authorization matrix and demo isolation review. Production business mutation tests were deliberately deferred.

[Live application](https://stockflow-management.netlify.app/) · [Case study](https://thabo.netlify.app/stockflow.html) · [Receipt optimization](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/main/docs/receipt-history-optimization.md) · [Frontend technical debt](https://github.com/AriesMaster/StockPurchaseOrderFrontend/blob/main/docs/technical-debt-review-2026-12-03.md)

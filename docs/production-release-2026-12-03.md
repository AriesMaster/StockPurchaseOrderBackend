# Production release record

## Production engineering release — 3 December 2026

Both frontend and backend are live on Netlify and Render after reviewed squash merges and passing post-merge CI. Public homepage, mobile login, demo availability and same-origin API proxy checks passed; backend health returned UP. The post-release authenticated browser run timed out; all four demo roles and cross-role access still need individual verification. Earlier owner-confirmed login results are historical, not new regression results.

- [Backend PR #11](https://github.com/AriesMaster/StockPurchaseOrderBackend/pull/11) · [CI](https://github.com/AriesMaster/StockPurchaseOrderBackend/actions/runs/47128304630).
- [Frontend PR #11](https://github.com/AriesMaster/StockPurchaseOrderFrontend/pull/11) · [CI](https://github.com/AriesMaster/StockPurchaseOrderFrontend/actions/runs/47129631168).
- Receipt history: batched paginated header/line query replaces per-receipt reads; theoretical statement count for 100 receipts falls from 203 to 3, not measured latency. Regression coverage includes timestamp ties and multiline receipts.
- Angular: separated directory templates and SCSS, shared styles, latest-request cancellation and four regression cases.
- Remaining: authenticated receipt/history and role verification, catalogue styling dependency, stable API error codes, authorization matrix and demo isolation review. Production business mutation tests were deliberately deferred.

[Live application](https://stockflow-management.netlify.app/) · [Case study](https://thabo.netlify.app/stockflow.html) · [Receipt optimization](https://github.com/AriesMaster/StockPurchaseOrderBackend/blob/main/docs/receipt-history-optimization.md) · [Frontend technical debt](https://github.com/AriesMaster/StockPurchaseOrderFrontend/blob/main/docs/technical-debt-review-2026-12-03.md)

# Technical debt register

Initial source audit: 2026-11-30. Priorities are provisional. No runtime defect is established by these observations.

## SF-B01 — Dense Java formatting
- Status: Open; confirmed readability concern. Priority: Medium.
- Evidence: [PurchaseOrderService.java](../src/main/java/com/stockpurchaseorder/backend/purchaseorder/service/PurchaseOrderService.java) uses compressed assignments, wildcard imports and fully qualified inline types.
- Impact: Harder to review transaction and validation logic.
- Proposed action: Apply consistent Java formatting and explicit imports; separate behavior changes into independently reviewed PRs.
- Acceptance: Readable formatting; unchanged public contracts, transaction boundaries and locking order; Java CI passes.

## Review backlog (unverified)
Review domain versus persistence responsibilities, transaction isolation, exception handling, security and test coverage. Record concrete findings before classifying them as debt.

Frontend debt is tracked in the [frontend register](https://github.com/AriesMaster/StockPurchaseOrderFrontend/blob/main/docs/technical-debt.md).

## Workflow
Record evidence, priority, owner (unassigned until planned), status, acceptance criteria and resolving PR. Close only after regression verification.

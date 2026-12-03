# Receipt history query optimization — 2026-12-03

Technical debt SF-05: the history endpoint previously performed three fixed statements (order existence, total count and receipt IDs) plus two statements per receipt (header and lines). A page of 100 receipts therefore required 203 SQL statements at the service level.

The replacement uses three fixed statements: existence, total count and one paginated CTE/left join. The CTE pages receipt headers before joining their lines, retaining the existing descending recorded_at/id order and ascending SKU order. Grouping in Java preserves receipt boundaries and nullable actor IDs. An empty page still returns the total count. The single-receipt lookup and all transactional receiving/idempotency writes remain unchanged.

Existing indexes: V8 ix_receipt_order_recorded covers purchase_order_id and descending recorded_at/id; V1 receipt_line primary key covers receipt_id/sku. No additional index was needed for this change.

Statement counts are derived from source, not measured production timings. Two PostgreSQL integration tests cover stable timestamp ties, paging, empty pages, receipt metadata, and multi-line receipt completeness. No production data accessed; CI and representative EXPLAIN ANALYZE benchmarking remain required.

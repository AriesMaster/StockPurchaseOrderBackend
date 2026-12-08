# StockFlow performance baseline — 8 December 2026

## Hosted baseline (before optimization deployment)

Render free Docker service in Frankfurt; Supabase PostgreSQL 17 in Frankfurt. Measurements were taken against the existing deployed backend, not this feature branch.

| Measurement | Result |
|---|---:|
| First health request (end-to-end) | 194.791 s |
| Logged Spring Boot startup | 162.202 s |
| Logged Hikari initialization, hosted | 8.708 s |
| Warm health (4 requests, mean total) | 616 ms |
| Warm demo status (5 requests, mean total) | 575 ms |
| Warm CSRF (5 requests, mean total) | 652 ms |
| All warm public requests (14, mean total) | 614 ms |

All 15 public requests succeeded. HTTP timings include network and TLS overhead. There is only one measured cold request; these are not load-test percentiles. Authenticated latency remains unmeasured.

## Read-only database review

Estimated live rows from pg_stat_user_tables: app_user 8, auth_session 47, product 30, inventory_balance 1, purchase_order 5, receipt 1, stock_movement 1.

Read-only EXPLAIN (ANALYZE, BUFFERS) on the hosted database:

| Query | Planning | Execution | Plan |
|---|---:|---:|---|
| Combined inventory aggregation | 3.230 ms | 2.483 ms | Hash join and sequential scans |
| Recent purchase orders, creation-date range and sort, limit 20 | 5.489 ms | 1.155 ms | Sequential scan and sort |

These are single executions on a very small demo dataset, not controlled before/after tests; they exclude the application-to-database round trip. Existing indexes cover account email and ID, session ID and user ID, status-filtered purchase orders, per-order receipts, and stock movement lookup. At this scale, sequential scans can be appropriate. Defer additional indexes until representative data and plans demonstrate a benefit. Potential future candidates include purchase_order(created_at, id) for unfiltered order/date-range queries and receipt(recorded_at) for cross-order reporting.

The local PostgreSQL integration test logged Hikari initialization of approximately 98 ms. This is a different environment (local Docker, different resources and network), not proof that connection-pool configuration causes the hosted delay.

## Changes on feature branch and verification

- Demo account provisioning duration instrumentation: 2 targeted tests passed.
- JWT validation: two database lookups combined into one; local regression tests passed.
- Login: removed repeated email lookup, retaining fresh checks; 27 selected authentication/instrumentation tests passed.
- Dashboard inventory summary: three SQL queries combined into one. PostgreSQL Testcontainers suite: 39 passed, zero errors/failures/skips; eight Flyway migrations applied.

These changes have not yet been deployed. Query-count reductions are code-path improvements, not measured percentage reductions in response time.

## Next measurement gates

1. Measure warm authenticated login and dashboard response using the public synthetic demo account without logging credentials or tokens.
2. Measure application startup and readiness on a comparable hosted configuration.
3. Inspect connection acquisition/pending metrics and provisioning duration before tuning Hikari.
4. Compare cold and warm timings after deployment with the same endpoint, client and workload.
5. Run the full Maven verification suite and review CI before release.

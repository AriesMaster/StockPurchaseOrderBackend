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

## Constrained local JVM experiment (December 8, 2026)

The cached Java 21 Docker image containing the demo provisioning optimization was tested with 0.1 CPU and 512 MB RAM against fresh isolated PostgreSQL databases. The default JVM did not reach readiness within 480 seconds. The C1-only variant (`-XX:TieredStopAtLevel=1`) reached readiness in 370.376 seconds; Spring Boot reported 313.405 seconds to context startup, demo provisioning took 18.732 seconds, and mean warm health response time across ten requests was 195.7 ms.

The C1 run completed 109.624 seconds below the default timeout threshold. The default startup duration is unknown, so this is not an exact speedup measurement. Fresh schema migrations, local Docker/WSL resource contention, sequential single trials and the difference between a local CPU quota and the hosted environment limit comparability. Health requests do not characterize authenticated API throughput or Argon2 password verification performance. Keep the default production JVM configuration until repeatable startup and representative warm workload measurements justify changing it. The benchmark script remains available at `scripts/performance/compare-jvm-startup.ps1`.

## Hosted authenticated baseline (before deployment)

Measured on December 8, 2026 using `scripts/performance/benchmark-authenticated-api.ps1` against the existing production Render API, with the public purchasing-officer demo account, an untimed health warm-up, three independent login sessions, five dashboard requests per session, and logout cleanup.

| Endpoint | Requests | Mean (ms) | Min (ms) | Max (ms) |
|---|---:|---:|---:|---:|
| CSRF | 3 | 638.43 | 300.86 | 1104.45 |
| Login | 3 | 4410.75 | 922.76 | 11074.44 |
| Dashboard | 15 | 567.44 | 314.22 | 1012.94 |

All 21 measured requests succeeded (CSRF 204; login and dashboard 200). Login trials: 11074.44, 922.76, 1235.04 ms; median 1235.04 ms. The first login was unusually slow despite the health warm-up; subsequent two averaged 1078.90 ms. Its cause is unconfirmed. Dashboard samples in order: 1012.94, 505.66, 514.80, 544.94, 573.98, 396.77, 325.40, 613.88, 708.83, 663.58, 607.80, 415.31, 605.78, 314.22, 707.74 ms. CSRF: 1104.45, 300.86, 509.97 ms. Retain all observations, distinguish first login from subsequent requests, and repeat the exact script after deployment. These are sequential end-to-end client measurements, not isolated server latency or load-test percentiles.

Final pre-release verification: backend 143/143 tests passed locally (Maven clean verify, executable JAR packaged), frontend 162/162 passed locally, production Angular build 319.84 kB initial raw / 86.81 kB estimated transfer. Both code-change commits passed GitHub Actions (backend 39f07ad; frontend ceb4682). No production changes at the time of the baseline.

# Database setup and operations

## Current migration checkpoint — 29 November 2026

The active backend branch contains Flyway V1–V8. All eight passed isolated PostgreSQL verification. Do not edit or reorder applied migrations.

| Version | Change |
|---|---|
| V1 | Initial product, purchase-order, receipt and inventory schema. |
| V2 | Authentication tables and role constraints. |
| V3 | Supplier table. |
| V4 | Product price, active and version columns. |
| V5 | Supplier reference and order name/price snapshots. |
| V6 | Supplier-product catalogue. |
| V7 | Approval state and audit fields. |
| V8 | Receipt employee audit and index. |

The Flyway history security script remains a separate operator-run administration step.

## Local configuration

StockFlow uses Supabase PostgreSQL 17.12 in the current development environment. Use the session pooler on IPv4 (port 5432) or an appropriate direct connection. Set environment variables outside source control:

| Variable | Value |
|---|---|
| STOCKFLOW_DB_URL | `jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require` |
| STOCKFLOW_DB_USERNAME | Session pooler username from Supabase Connect, including project identifier |
| `STOCKFLOW_DB_PASSWORD` | Database password |
| `STOCKFLOW_JWT_SECRET_BASE64` | Base64-encoded signing key that decodes to at least 32 bytes. Required for API startup. |

Restart the IDE after changing persistent Windows user variables. Never print or commit the password. sslmode=require encrypts traffic but does not verify server identity; configure certificate verification for production. Use least-privilege runtime credentials before production.

## Startup and migrations

Run `.\mvnw.cmd spring-boot:run` on Windows. Flyway applies V1–V8 to a fresh feature-branch database; Hibernate uses ddl-auto=validate. HikariCP maximum pool size is 3, minimum idle 1.

After initial migration, stop the backend and run the [history security script](../scripts/database/secure_flyway_history.sql) as the database owner in a transaction outside Flyway. This enables RLS and revokes direct client privileges on Flyway's history table. The script is separate from schema migrations to avoid migration-history lock conflicts. Repeat the administration step for new databases.

Verify with:

```sql
SELECT version, description, success FROM public.flyway_schema_history ORDER BY installed_rank;
SELECT tablename, rowsecurity FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename;
```

Expect V1 through V8 to report success = true. Review the `rowsecurity` flag for the application tables and the Flyway history table. Restart and check http://localhost:8080/actuator/health for UP.

## Verification record — 29 November 2026

- Maven clean verify: 132 tests passed, including PostgreSQL receipt transactions and reporting aggregates.
- Angular local browser: independent approval, full delivery posting, stock reconciliation and reporting totals confirmed. Partial receipt and rejection checks remain pending.
- Query the migration history above to independently confirm V8 on Supabase.
- HikariCP connection-validation warnings should be reviewed before release; do not change the pool blindly.
- Keep test configuration isolated and secrets out of source control.

The development database connection currently uses a privileged role. RLS is not a substitute for application authorization. Review least-privilege credentials, production TLS verification, latest cloud deployment and browser workflows before a public release.

Reporting reuses V1–V8 and needs no schema changes. Before production, measure aggregate query plans on realistic volumes and review index needs rather than adding speculative indexes.

## Recruiter readiness checkpoint — 29 November 2026

29 November 2026 recruiter checkpoint: backend Maven verification passed 134 tests (zero failures, errors or skips); latest Angular CI passed 150 tests in 24 files and production build. The earlier local frontend screenshot records 148 passing tests before the successful pull. Render and Netlify published backend b24d6cc and frontend 1ab9f57 respectively. Hosted demo status returned enabled=true, four reserved accounts were confirmed active in PostgreSQL, and all four hosted logins were confirmed by the project owner. Full hosted lifecycle, partial receipt, rejection, report exports and security/performance review remain outstanding.

See [engineering evidence](engineering-evidence.md) and [public demo](public-demo.md).

# Database evidence

Snapshot of 13 application tables inspected in Supabase PostgreSQL on 2026-11-30.

- [Schema](schema.sql)
- [Relationships](erd.md)
- [Fictional seed data](seed.sql)
- [Example queries](example-queries.sql)

Flyway migrations remain authoritative. This is not a complete backup: excludes migration history, policies, grants, triggers and functions. No production rows or credentials. Use only an isolated empty local PostgreSQL database. The database-evidence GitHub Actions workflow executes schema, fictional seed and reporting queries against isolated PostgreSQL 17. The queries illustrate joins, CTEs, window functions, monthly reporting and receipt reconciliation.

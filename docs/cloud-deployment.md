# Cloud deployment and operations

**Status:** Netlify published the Angular development preview from feature/auth-ui; Render deployed feature/auth-persistence, and its public Actuator health endpoint returned UP on 26 November 2026. The Netlify CSRF proxy response was also verified. The 29 November test and build results cover approval, receiving, inventory and reporting locally; later UI and public shell updates passed frontend CI. A hosted browser walkthrough remains pending.

- Frontend: https://stockflow-management.netlify.app/
- Backend health: https://stockflow-backend-5cke.onrender.com/actuator/health

```mermaid
flowchart LR
  U[Browser] -->|HTTPS| N[Netlify Angular SPA]
  N -->|API proxy HTTPS| R[Render Docker Spring Boot]
  R -->|JDBC TLS| P[(Supabase PostgreSQL)]
  G[GitHub source] --> N
  G --> R
  C[GitHub Actions CI] -. verifies .-> G
```

## Build and runtime

Netlify uses Node 26.13.0, npm run build and dist/stock-purchase-order-frontend/browser. The feature branch netlify.toml routes /api/* to Render before the SPA fallback. Render builds a multi-stage Docker image with Maven and Java 21 JDK, then runs the executable JAR on Java 21 JRE as a non-root user. The cloud profile uses Render's PORT, disables public OpenAPI documentation and exposes Actuator health. Local Docker Desktop uses WSL 2.

## Configuration

Render requires SPRING_PROFILES_ACTIVE=cloud, STOCKFLOW_DB_URL, STOCKFLOW_DB_USERNAME, STOCKFLOW_DB_PASSWORD and STOCKFLOW_JWT_SECRET_BASE64. Keep values secret; no database or signing secrets are required on Netlify. Flyway manages schema migrations. Do not modify applied migrations.

## Verification and limitations

- Local backend verification on 29 November: Maven clean verify passed 132 tests and packaged the JAR.
- Local frontend verification on 29 November: Angular production build succeeded and 145 Vitest tests passed at the reporting milestone. Later UI and homepage/navigation CI passed.
- Isolated PostgreSQL: Flyway V1–V8 validated; verify the latest Supabase migration history before release.
- Cloud health and Netlify CSRF proxy: verified on 26 November.
- Pending: verify deployment of the latest approval, receiving, inventory, reporting and UI workflows, then exercise cloud login and role permissions in a browser.
- Isolated accounts for public demo access are planned.
- Free Render instances may sleep and introduce cold-start delays.
- GitHub Actions verifies builds/tests separately from Docker packaging; check the current run before promoting changes.

Latest frontend homepage/header/footer CI: https://github.com/AriesMaster/StockPurchaseOrderFrontend/actions/runs/46260616819. CI success does not prove deployment or hosted browser acceptance. Keep public demo access disabled until isolated and verified.

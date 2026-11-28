# Cloud deployment and operations

**Status:** Netlify published the Angular development preview from feature/auth-ui; Render deployed feature/auth-persistence, and its public Actuator health endpoint returned UP on 26 November 2026. The Netlify CSRF proxy response was also verified. The 28 November test and build results cover approval, receiving and inventory locally. A hosted browser walkthrough remains pending.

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

- Local backend verification on 28 November: Maven clean verify passed 130 tests and packaged the JAR.
- Local frontend verification on 28 November: Angular production build succeeded and 141 Vitest tests passed.
- Isolated PostgreSQL: Flyway V1–V8 validated; verify the latest Supabase migration history before release.
- Cloud health and Netlify CSRF proxy: verified on 26 November.
- Pending: verify deployment of the latest approval, receiving and inventory workflows, then exercise cloud login and role permissions in a browser.
- Isolated accounts for public demo access are planned.
- Free Render instances may sleep and introduce cold-start delays.
- GitHub Actions verifies builds/tests separately from Docker packaging; check the current run before promoting changes.

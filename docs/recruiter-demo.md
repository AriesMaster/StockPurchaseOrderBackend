# Recruiter demo release

Deploy release/recruiter-demo to a separate Render service and new empty Supabase project. Never reuse employee data, credentials or signing keys. Public reads contain synthetic records; there are no public passwords or sessions, employee administration or business mutations.

1. Run [demo-database-marker.sql](demo-database-marker.sql) in the new Supabase project's SQL editor. Never run it against the employee database. The separate marker schema keeps Flyway's application schema empty.
2. Create a Render Docker service from release/recruiter-demo. Set SPRING_PROFILES_ACTIVE=cloud,demo, dedicated STOCKFLOW_DB_URL, STOCKFLOW_DB_USERNAME, STOCKFLOW_DB_PASSWORD and a new STOCKFLOW_JWT_SECRET_BASE64.
3. Flyway V1–V8 and the guarded transactional fixture initialize six sample orders, six products and receipt/stock history. Missing marker or a nonempty unseeded business database stops startup. All audit actors are disabled. Do not add real records to this database.
4. Verify /actuator/health, /api/demo/status (mode=read-only-demo), sample orders and inventory. Verify employee GET and all mutations are forbidden.
5. Deploy the frontend release/recruiter-demo branch to a separate Netlify site; set STOCKFLOW_DEMO_API_ORIGIN to the actual new Render HTTPS origin. Publish its verified URL only after acceptance checks.
6. Continue development on the feature branches; promote verified changes intentionally. Demo dates are fixed at first seed; expand report filters when needed.

No demo profile is enabled on the existing development deployment. Public uptime is subject to hosting capacity. Use supervised private access or evidence screenshots to demonstrate write workflows; the public demo is read-only.

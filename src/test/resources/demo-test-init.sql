-- Supabase-compatible roles for isolated test containers only.
CREATE ROLE anon NOLOGIN;
CREATE ROLE authenticated NOLOGIN;

-- Run only in a NEW dedicated empty Supabase demo project.
CREATE SCHEMA stockflow_demo_guard;
CREATE TABLE stockflow_demo_guard.environment (
 name text PRIMARY KEY CHECK (name='recruiter-demo-v1'),
 seeded boolean NOT NULL DEFAULT false
);
INSERT INTO stockflow_demo_guard.environment(name) VALUES ('recruiter-demo-v1');
REVOKE ALL ON SCHEMA stockflow_demo_guard FROM PUBLIC, anon, authenticated;
REVOKE ALL ON ALL TABLES IN SCHEMA stockflow_demo_guard FROM PUBLIC, anon, authenticated;

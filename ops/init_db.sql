-- Exécuté une fois par environnement, avant Flyway (partie 10.4)
CREATE EXTENSION IF NOT EXISTS citext;
CREATE ROLE noodo_migration LOGIN PASSWORD :'migration_password';
CREATE ROLE noodo_app LOGIN PASSWORD :'app_password';
DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'noodo_admin') THEN
    CREATE ROLE noodo_admin LOGIN BYPASSRLS;
  END IF;
END $$;
ALTER SCHEMA public OWNER TO noodo_migration;
GRANT CONNECT ON DATABASE noodo TO noodo_app;
GRANT USAGE ON SCHEMA public TO noodo_app;
ALTER DEFAULT PRIVILEGES FOR ROLE noodo_migration IN SCHEMA public
  GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO noodo_app;
ALTER DEFAULT PRIVILEGES FOR ROLE noodo_migration IN SCHEMA public
  GRANT USAGE, SELECT ON SEQUENCES TO noodo_app;

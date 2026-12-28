-- =============================================================================
-- Initialisation PostgreSQL de NOODO (executee une fois par environnement, avant Flyway)
-- Cree l'extension citext et les trois roles :
--   noodo_migration : proprietaire des objets et executant des migrations Flyway
--   noodo_app       : role applicatif soumis aux politiques RLS (noodo.compte_id)
--   noodo_admin     : role d'administration avec BYPASSRLS pour le support
-- Les mots de passe sont passes par psql -v (voir docker-init-db.sh).
-- =============================================================================
CREATE EXTENSION IF NOT EXISTS citext;
CREATE ROLE noodo_migration LOGIN PASSWORD :'migration_password';
CREATE ROLE noodo_app LOGIN PASSWORD :'app_password';
DO $$
BEGIN
  -- Idempotent : ne recree pas le role admin s'il existe deja.
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'noodo_admin') THEN
    CREATE ROLE noodo_admin LOGIN BYPASSRLS;
  END IF;
END $$;
-- Droits sur le schema public et privileges par defaut pour le role applicatif.
ALTER SCHEMA public OWNER TO noodo_migration;
GRANT CONNECT ON DATABASE noodo TO noodo_app;
GRANT USAGE ON SCHEMA public TO noodo_app;
ALTER DEFAULT PRIVILEGES FOR ROLE noodo_migration IN SCHEMA public
  GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO noodo_app;
ALTER DEFAULT PRIVILEGES FOR ROLE noodo_migration IN SCHEMA public
  GRANT USAGE, SELECT ON SEQUENCES TO noodo_app;

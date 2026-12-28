#!/usr/bin/env bash
# Appele par l'entrypoint PostgreSQL de docker-compose au premier demarrage :
# execute init_db.sql en injectant les mots de passe des roles via psql -v.
set -euo pipefail

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v migration_password="${DB_MIGRATION_PASSWORD:-dev}" \
  -v app_password="${DB_PASSWORD:-dev}" \
  -f /opt/noodo/init_db.sql

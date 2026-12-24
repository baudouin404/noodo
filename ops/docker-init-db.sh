#!/usr/bin/env bash
set -euo pipefail

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v migration_password="${DB_MIGRATION_PASSWORD:-dev}" \
  -v app_password="${DB_PASSWORD:-dev}" \
  -f /opt/noodo/init_db.sql

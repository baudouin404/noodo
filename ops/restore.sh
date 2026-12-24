#!/usr/bin/env bash
# restore.sh <fichier.dump> : restauration dans une base VIERGE
set -euo pipefail
aws s3 cp "s3://$BACKUP_BUCKET/$1" /tmp/restore.dump
createdb -h "$DB_HOST" -U noodo_migration noodo_restore
pg_restore -h "$DB_HOST" -U noodo_migration -d noodo_restore --no-owner /tmp/restore.dump
psql -h "$DB_HOST" -U noodo_migration -d noodo_restore -c "select count(*) from operation; select count(*) from compte;"
rm -f /tmp/restore.dump

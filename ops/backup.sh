#!/usr/bin/env bash
# backup.sh : copie hors instance, chiffrée (en plus des instantanés RDS)
set -euo pipefail
F="noodo-$(date -u +%Y%m%dT%H%M%SZ).dump"
PGPASSWORD="$(aws secretsmanager get-secret-value --secret-id noodo/db-migration-password --query SecretString --output text)" \
  pg_dump -h "$DB_HOST" -U noodo_migration -Fc -f "/tmp/$F" noodo
aws s3 cp "/tmp/$F" "s3://$BACKUP_BUCKET/$F" --sse aws:kms --sse-kms-key-id "$KMS_KEY"
rm -f "/tmp/$F"

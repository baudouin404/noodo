#!/usr/bin/env bash
# Sauvegarde quotidienne chiffree de PostgreSQL :
# pg_dump au format custom, upload S3 avec chiffrement KMS, puis suppression locale.
# Variables attendues : DB_HOST, BACKUP_BUCKET, KMS_KEY et acces AWS Secrets Manager.
set -euo pipefail
F="noodo-$(date -u +%Y%m%dT%H%M%SZ).dump"
# Le mot de passe est lu a la volee depuis Secrets Manager (jamais ecrit sur disque).
PGPASSWORD="$(aws secretsmanager get-secret-value --secret-id noodo/db-migration-password --query SecretString --output text)" \
  pg_dump -h "$DB_HOST" -U noodo_migration -Fc -f "/tmp/$F" noodo
aws s3 cp "/tmp/$F" "s3://$BACKUP_BUCKET/$F" --sse aws:kms --sse-kms-key-id "$KMS_KEY"
rm -f "/tmp/$F"

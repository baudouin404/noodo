#!/usr/bin/env bash
# Restauration d'un dump S3 dans une base VIERGE noodo_restore :
# telecharge l'archive, cree la base, restaure sans ownership puis verifie les volumes.
# Usage : ./restore.sh <fichier.dump>
set -euo pipefail
aws s3 cp "s3://$BACKUP_BUCKET/$1" /tmp/restore.dump
createdb -h "$DB_HOST" -U noodo_migration noodo_restore
pg_restore -h "$DB_HOST" -U noodo_migration -d noodo_restore --no-owner /tmp/restore.dump
# Verification rapide du nombre d'operations et de comptes restaures.
psql -h "$DB_HOST" -U noodo_migration -d noodo_restore -c "select count(*) from operation; select count(*) from compte;"
rm -f /tmp/restore.dump

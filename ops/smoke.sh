#!/usr/bin/env bash
# Smoke test post-deploiement : verifie que l'API repond et que la securite de base est active.
# Usage : ./smoke.sh https://api.example.com
set -euo pipefail
API="$1"
# 1) Liveness/readiness Actuator doit repondre UP.
curl -fsS "$API/actuator/health/readiness" | grep -q '"status":"UP"'
# 2) Le document OpenAPI doit etre accessible (200).
curl -fsS -o /dev/null -w "%{http_code}" "$API/api/v1/openapi.json" | grep -q 200
# 3) Une connexion invalide doit etre refusee (401).
code=$(curl -s -o /dev/null -w "%{http_code}" -X POST "$API/api/v1/auth/connexion" -H 'Content-Type: application/json' -d '{"telephone":"+22600000000","motDePasse":"x"}')
[ "$code" = "401" ]
# 4) Un endpoint protege doit refuser l'acces sans jeton (401).
code=$(curl -s -o /dev/null -w "%{http_code}" "$API/api/v1/operations")
[ "$code" = "401" ]
echo "Smoke OK"

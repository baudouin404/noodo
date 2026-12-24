#!/usr/bin/env bash
set -euo pipefail
API="$1"
curl -fsS "$API/actuator/health/readiness" | grep -q '"status":"UP"'
curl -fsS -o /dev/null -w "%{http_code}" "$API/api/v1/openapi.json" | grep -q 200
code=$(curl -s -o /dev/null -w "%{http_code}" -X POST "$API/api/v1/auth/connexion" -H 'Content-Type: application/json' -d '{"telephone":"+22600000000","motDePasse":"x"}')
[ "$code" = "401" ]
code=$(curl -s -o /dev/null -w "%{http_code}" "$API/api/v1/operations")
[ "$code" = "401" ]
echo "Smoke OK"

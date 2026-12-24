#!/usr/bin/env bash
set -euo pipefail
TAG="$1"
: "${CLUSTER:?}" "${SERVICE:?}" "${FAMILY:=noodo-api}" "${ECR:?}"
TD=$(aws ecs describe-task-definition --task-definition "$FAMILY" --query taskDefinition)
NEW=$(echo "$TD" | jq --arg IMG "$ECR/noodo-api:$TAG" '.containerDefinitions[0].image=$IMG | del(.taskDefinitionArn,.revision,.status,.requiresAttributes,.compatibilities,.registeredAt,.registeredBy)')
ARN=$(aws ecs register-task-definition --cli-input-json "$NEW" --query taskDefinition.taskDefinitionArn --output text)
aws ecs update-service --cluster "$CLUSTER" --service "$SERVICE" --task-definition "$ARN" --deployment-configuration "minimumHealthyPercent=100,maximumPercent=200"
aws ecs wait services-stable --cluster "$CLUSTER" --services "$SERVICE"
echo "Déployé : $ARN"

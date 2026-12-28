#!/usr/bin/env bash
# Deploiement blue/green simplifie de l'API sur AWS ECS :
# enregistre une nouvelle revision de task definition avec le tag d'image fourni,
# met a jour le service puis attend la stabilisation.
# Variables attendues : CLUSTER, SERVICE, ECR (et FAMILY optionnel, defaut noodo-api).
set -euo pipefail
TAG="$1"
: "${CLUSTER:?}" "${SERVICE:?}" "${FAMILY:=noodo-api}" "${ECR:?}"
# Recupere la task definition courante et retire les champs en lecture seule.
TD=$(aws ecs describe-task-definition --task-definition "$FAMILY" --query taskDefinition)
NEW=$(echo "$TD" | jq --arg IMG "$ECR/noodo-api:$TAG" '.containerDefinitions[0].image=$IMG | del(.taskDefinitionArn,.revision,.status,.requiresAttributes,.compatibilities,.registeredAt,.registeredBy)')
ARN=$(aws ecs register-task-definition --cli-input-json "$NEW" --query taskDefinition.taskDefinitionArn --output text)
# Déploiement progressif : conserve 100% des taches saines, double temporairement la capacite.
aws ecs update-service --cluster "$CLUSTER" --service "$SERVICE" --task-definition "$ARN" --deployment-configuration "minimumHealthyPercent=100,maximumPercent=200"
aws ecs wait services-stable --cluster "$CLUSTER" --services "$SERVICE"
echo "Déployé : $ARN"

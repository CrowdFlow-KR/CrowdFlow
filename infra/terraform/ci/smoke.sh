#!/usr/bin/env bash
# Black-box tests: the Postman collection (Newman) against a deployed environment, through its API Gateway.
# The same collection CI runs against docker compose. The "0. Health" folder is skipped: actuator is not
# exposed publicly. Folders can be skipped with SKIP (exact names separated by "|").
#
# Usage:  ci/smoke.sh <api endpoint> <admin email> <admin password> <n8n url> [report name]
set -euo pipefail
cd "$(dirname "$0")/../../.."

api="${1:?Usage: ci/smoke.sh <api> <admin email> <admin password> <n8n url> [report]}"
admin_email="${2:?admin email}"
admin_password="${3:?admin password}"
n8n="${4:?n8n url}"
report="${5:-smoke}"
skip="${SKIP:-0. Health}"

collection="tests/e2e/CrowdFlow.postman_collection.json"
folders=()
while IFS= read -r folder; do
  folder="${folder%$'\r'}"
  [[ "|$skip|" == *"|$folder|"* ]] || folders+=(--folder "$folder") # exact names, not patterns
done < <(node -e 'for (const f of require(require("path").resolve(process.argv[1])).item) console.log(f.name)' "$collection")

# ECS reports the services stable before the API Gateway VPC link reaches them, which answers 502/503
# for a few minutes on a new environment. Wait until every service answers through the gateway.
for path in /api/auth/me /api/venues /api/alerts /api/notifications/channels; do
  for attempt in $(seq 1 60); do
    code="$(curl -s -o /dev/null -w "%{http_code}" "$api$path" || echo 000)"
    [[ "$code" =~ ^[234] ]] && break
    [[ "$attempt" == 60 ]] && { echo "$path still answers $code after 10 minutes"; exit 1; }
    sleep 10
  done
  echo "$path answers $code"
done

echo "Black-box tests through $api"
export MSYS_NO_PATHCONV=1
mkdir -p tests/e2e/results
docker run --rm -v "$PWD/tests/e2e:/etc/newman" postman/newman:6.1.3-alpine \
  run CrowdFlow.postman_collection.json -e CrowdFlow-Local.postman_environment.json \
  --env-var "authUrl=$api" --env-var "venueUrl=$api" --env-var "alertUrl=$api" --env-var "notificationUrl=$api" \
  --env-var "n8nUrl=$n8n" --env-var "adminEmail=$admin_email" --env-var "adminPassword=$admin_password" \
  "${folders[@]}" \
  --reporters cli,junit --reporter-junit-export "results/$report.xml"

#!/usr/bin/env bash
# Runs the end-to-end Postman collection against an environment deployed in AWS, through its
# API Gateway: the same tests CI runs against docker compose, now against the real deployment.
#
# Usage (from infra/terraform, in Git Bash):  ./smoke.sh qa-1
# Folders can be skipped with SKIP (exact folder names separated by "|").
set -euo pipefail
cd "$(dirname "$0")"

account="${1:?Usage: ./smoke.sh <account>}"
skip="${SKIP:-0. Health}" # actuator is not exposed publicly

output() { ./tf.sh "$account" output -raw "$1" | tr -d '\r'; }
api="$(output api_endpoint)"
admin_email="$(output admin_email)"
admin_password="$(output admin_password)"
# n8n runs on Elastic Beanstalk; its audit webhook proves it consumed this run's venue.changed events.
n8n="$(./tf.sh "$account" output -json test_urls | node -e 'let s="";process.stdin.on("data",d=>s+=d).on("end",()=>console.log(JSON.parse(s).n8n))')"

collection="../../tests/e2e/CrowdFlow.postman_collection.json"
folders=()
while IFS= read -r folder; do
  folder="${folder%$'\r'}"
  [[ "|$skip|" == *"|$folder|"* ]] || folders+=(--folder "$folder") # exact names, not patterns
done < <(node -e 'for (const f of require(process.argv[1]).item) console.log(f.name)' "$collection")

echo "Smoke test of $account through $api"
export MSYS_NO_PATHCONV=1
mkdir -p ../../tests/e2e/results
docker run --rm -v "$PWD/../../tests/e2e:/etc/newman" postman/newman:6.1.3-alpine \
  run CrowdFlow.postman_collection.json -e CrowdFlow-Local.postman_environment.json \
  --env-var "authUrl=$api" --env-var "venueUrl=$api" \
  --env-var "n8nUrl=$n8n" --env-var "adminEmail=$admin_email" --env-var "adminPassword=$admin_password" \
  "${folders[@]}" \
  --reporters cli,junit --reporter-junit-export "results/smoke-$account.xml"

#!/usr/bin/env bash
# Runs the end-to-end Postman collection against an environment deployed in AWS, through its
# API Gateway: the same tests CI runs against docker compose, now against the real deployment.
#
# Usage (from infra/terraform, in Git Bash):  ./smoke.sh qa-1
# Folders can be skipped with SKIP (exact folder names separated by "|").
set -euo pipefail
cd "$(dirname "$0")"

account="${1:?Usage: ./smoke.sh <account>}"

output() { ./tf.sh "$account" output -raw "$1" | tr -d '\r'; }
api="$(output api_endpoint)"
admin_email="$(output admin_email)"
admin_password="$(output admin_password)"
# n8n runs on Elastic Beanstalk; its audit webhook proves it consumed this run's venue.changed events.
n8n="$(./tf.sh "$account" output -json test_urls | node -e 'let s="";process.stdin.on("data",d=>s+=d).on("end",()=>console.log(JSON.parse(s).n8n))')"

echo "Smoke test of $account"
ci/smoke.sh "$api" "$admin_email" "$admin_password" "$n8n" "smoke-$account"

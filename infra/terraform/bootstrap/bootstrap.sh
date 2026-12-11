#!/usr/bin/env bash
# Creates (or updates) the Terraform state backend of one Learner Lab account: the S3 bucket
# crowdflow-tfstate-<account id> and the DynamoDB table crowdflow-tfstate-lock (state-backend.yml).
# Idempotent: running it again on an account that already has the backend changes nothing.
#
# Usage (from infra/terraform, in Git Bash):  ./bootstrap/bootstrap.sh qa-2
# In CI the AWS CLI of the runner is used:   CROWDFLOW_AWS_CLI=aws ./bootstrap/bootstrap.sh qa-2
set -euo pipefail
cd "$(dirname "$0")/.."

account="${1:?Usage: ./bootstrap/bootstrap.sh <account>}"
stack="crowdflow-tfstate"

export MSYS_NO_PATHCONV=1
if [[ "${CROWDFLOW_AWS_CLI:-docker}" == "aws" ]]; then
  aws_cli() { aws "$@"; }
  template="bootstrap/state-backend.yml"
else
  env_file="accounts/$account.env"
  [[ -f "$env_file" ]] || { echo "Missing $env_file (see accounts/account.env.example)"; exit 1; }
  # The aws container only sees the mounted bootstrap folder.
  aws_cli() { TF_ACCOUNT_ENV="$env_file" docker compose run --rm -T -v "$PWD/bootstrap:/bootstrap" aws "$@"; }
  template="/bootstrap/state-backend.yml"
fi

echo "Deploying the state backend of $account (stack $stack)..."
aws_cli cloudformation deploy --stack-name "$stack" --template-file "$template" --no-fail-on-empty-changeset

aws_cli cloudformation describe-stacks --stack-name "$stack" \
  --query 'Stacks[0].Outputs[].[OutputKey,OutputValue]' --output text

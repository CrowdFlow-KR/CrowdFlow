#!/usr/bin/env bash
# Runs Terraform in Docker against one Learner Lab account.
# Each account has its own credentials file (accounts/<account>.env) and its own
# Terraform workspace, so the state of one account never mixes with another.
#
# Usage (from infra/terraform, in Git Bash):
#   ./tf.sh <account> whoami                     # AWS account ID of the pasted credentials
#   ./tf.sh <account> plan -out=<account>.tfplan
#   ./tf.sh <account> apply <account>.tfplan
#   ./tf.sh <account> output -raw ssh_via_bastion
#   ./tf.sh <account> destroy
set -euo pipefail
cd "$(dirname "$0")"

ACCOUNTS="shared qa-1 qa-2 qa-3 prod-1 prod-2 prod-3"

account="${1:-}"
if [[ -z "$account" || " $ACCOUNTS " != *" $account "* ]]; then
  echo "Usage: ./tf.sh <account> <terraform arguments>"
  echo "Accounts: $ACCOUNTS"
  exit 1
fi
shift

env_file="accounts/$account.env"
if [[ ! -f "$env_file" ]]; then
  echo "Missing $env_file. Copy accounts/account.env.example to $env_file and paste the lab credentials."
  exit 1
fi

case "$account" in
  qa-*) environment="qa" ;;
  prod-*) environment="prod" ;;
  *) environment="$account" ;;
esac

# Git Bash would otherwise rewrite container paths such as /workspace.
export MSYS_NO_PATHCONV=1

if [[ "${1:-}" == "whoami" ]]; then
  TF_ACCOUNT_ENV="$env_file" docker compose run --rm aws \
    sts get-caller-identity --query Account --output text
  exit 0
fi

if [[ ! -f "environments/$environment/main.tf" ]]; then
  echo "environments/$environment is not implemented yet."
  exit 1
fi

if ! grep -Eq '^TF_VAR_aws_account_id=[0-9]{12}[[:space:]]*$' "$env_file"; then
  echo "Set TF_VAR_aws_account_id in $env_file (get it with: ./tf.sh $account whoami)."
  exit 1
fi

export TF_ENV="$environment" TF_ACCOUNT_ENV="$env_file"
docker compose run --rm --entrypoint sh terraform -c '
  set -e
  [ -d .terraform ] || terraform init -input=false
  terraform workspace select -or-create "$0" > /dev/null
  exec terraform "$@"
' "$account" "$@"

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
#   ./tf.sh <account> migrate-state              # once: copy the old local state of <account> into S3
#
# State: S3 bucket crowdflow-tfstate-<account id> with the DynamoDB lock table crowdflow-tfstate-lock.
# If the bucket exists Terraform uses it (incremental apply); if not, it is created first (bootstrap/).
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

# Git Bash would otherwise rewrite container paths such as /repo.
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

account_id="$(grep -E '^TF_VAR_aws_account_id=' "$env_file" | cut -d= -f2 | tr -d '[:space:]')"
bucket="crowdflow-tfstate-$account_id"
export TF_ENV="$environment" TF_ACCOUNT_ENV="$env_file" TF_STATE_BUCKET="$bucket"

# The backend of this folder is re-initialised when the account changes; the marker remembers the last one.
marker="environments/$environment/.terraform/crowdflow-backend"
if [[ "$(cat "$marker" 2>/dev/null)" != "$bucket" ]]; then
  # Only a 404 means "no backend yet"; expired credentials or a denied call stop here.
  if head="$(docker compose run --rm -T aws s3api head-bucket --bucket "$bucket" 2>&1)"; then
    echo "State bucket $bucket found: incremental run."
  elif grep -q "404" <<< "$head"; then
    echo "State bucket $bucket not found: creating the backend first."
    ./bootstrap/bootstrap.sh "$account"
  else
    echo "Cannot check the state bucket $bucket:"
    echo "$head" | tail -n 3
    exit 1
  fi
  init="reconfigure"
else
  init="skip"
fi

migrate="no"
if [[ "${1:-}" == "migrate-state" ]]; then
  migrate="yes"
  local_state="environments/$environment/terraform.tfstate.d/$account/terraform.tfstate"
  [[ -f "$local_state" ]] || { echo "No local state at $local_state: nothing to migrate."; exit 0; }
  set -- state push "terraform.tfstate.d/$account/terraform.tfstate"
fi

docker compose run --rm --entrypoint sh -e TF_ENV -e TF_STATE_BUCKET -e INIT="$init" -e MIGRATE="$migrate" terraform -c '
  set -e
  if [ "$INIT" = "reconfigure" ] || [ ! -d .terraform ]; then
    terraform init -input=false -reconfigure \
      -backend-config="bucket=$TF_STATE_BUCKET" \
      -backend-config="key=$TF_ENV/terraform.tfstate" \
      -backend-config="region=${AWS_DEFAULT_REGION:-us-east-1}" \
      -backend-config="dynamodb_table=crowdflow-tfstate-lock" \
      -backend-config="encrypt=true" > /dev/null
    echo "$TF_STATE_BUCKET" > .terraform/crowdflow-backend
  fi
  terraform workspace select -or-create "$0" > /dev/null
  if [ "$MIGRATE" = "yes" ] && [ "$(terraform state list | wc -l)" -gt 0 ]; then
    echo "The S3 state of $0 is not empty: refusing to overwrite it."
    exit 1
  fi
  exec terraform "$@"
' "$account" "$@"

#!/usr/bin/env bash
# Initialises Terraform for one environment in GitHub Actions (the runner has terraform and the AWS CLI,
# and the lab credentials are already exported by aws-actions/configure-aws-credentials).
#
#   if the state bucket of the account exists -> init against it: incremental plan/apply
#   else                                      -> create it (bootstrap/), then init: first apply
#
# Usage (from infra/terraform):  ci/init.sh <qa|prod> <workspace, e.g. qa-2>
# Exports to $GITHUB_ENV: TF_VAR_aws_account_id, and TF_VAR_image_tag / TF_VAR_web_image_tag taken from
# the current state when the caller did not set them, so an infra-only apply never changes the images.
set -euo pipefail
cd "$(dirname "$0")/.."

environment="${1:?Usage: ci/init.sh <qa|prod> <workspace>}"
workspace="${2:?Usage: ci/init.sh <qa|prod> <workspace>}"
dir="environments/$environment"
env_out="${GITHUB_ENV:-/dev/null}"

account_id="$(aws sts get-caller-identity --query Account --output text)"
bucket="crowdflow-tfstate-$account_id"
echo "TF_VAR_aws_account_id=$account_id" >> "$env_out"

if head="$(aws s3api head-bucket --bucket "$bucket" 2>&1)"; then
  state="existing"
  echo "State bucket $bucket exists: incremental run."
elif grep -q "404" <<< "$head"; then
  state="new"
  echo "State bucket $bucket does not exist: bootstrapping it."
  CROWDFLOW_AWS_CLI=aws ./bootstrap/bootstrap.sh "$workspace"
else
  echo "::error::Cannot check the state bucket $bucket: $head"
  exit 1
fi

terraform -chdir="$dir" init -input=false \
  -backend-config="bucket=$bucket" \
  -backend-config="key=$environment/terraform.tfstate" \
  -backend-config="region=${AWS_REGION:-us-east-1}" \
  -backend-config="dynamodb_table=crowdflow-tfstate-lock" \
  -backend-config="encrypt=true"
terraform -chdir="$dir" workspace select -or-create "$workspace"

# Keep the deployed images unless the caller chose new ones.
if [[ "$state" == "existing" ]]; then
  for name in image_tag web_image_tag; do
    var="TF_VAR_$name"
    # An emptied state (after a destroy) has no outputs: Terraform then prints a warning, not a tag.
    current="$(terraform -chdir="$dir" output -no-color -raw "$name" 2>/dev/null || true)"
    if [[ -z "${!var:-}" && "$current" =~ ^[A-Za-z0-9._-]+$ ]]; then
      echo "$var=$current" >> "$env_out"
      echo "Keeping $name=$current"
    fi
  done
fi

{
  echo "### Terraform $environment ($workspace)"
  echo "- Account: \`$account_id\`"
  echo "- State: \`s3://$bucket/env:/$workspace/$environment/terraform.tfstate\` ($state)"
} >> "${GITHUB_STEP_SUMMARY:-/dev/null}"

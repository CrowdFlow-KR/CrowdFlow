#!/usr/bin/env bash
# Builds the service images and pushes them to the ECR of one Learner Lab account.
# The images job of .github/workflows/deploy.yml, for when it is run from a laptop.
#
# Usage (from infra/terraform, in Git Bash; ECR must exist: ./tf.sh <account> apply -target=module.ecr):
#   ./push-images.sh qa-1            # tag = current commit
#   ./push-images.sh qa-1 my-tag
# Then deploy that tag:  ./tf.sh qa-1 apply -var image_tag=<tag>
set -euo pipefail
cd "$(dirname "$0")"

account="${1:?Usage: ./push-images.sh <account> [tag]}"
tag="${2:-$(git rev-parse --short=12 HEAD)}"
# Every service with a Dockerfile, plus "web" (apps/web) when that folder exists.
services="${SERVICES:-$(cd ../../services && ls -d */Dockerfile 2>/dev/null | cut -d/ -f1 | tr "\n" " ")$([[ -f ../../apps/web/Dockerfile ]] && echo "web")}"
env_file="accounts/$account.env"
[[ -f "$env_file" ]] || { echo "Missing $env_file (see accounts/account.env.example)"; exit 1; }

if [[ -z "${2:-}" && -n "$(git status --porcelain -- ../../services ../../apps ../../packages)" ]]; then
  echo "services/, apps/ or packages/ have uncommitted changes: commit them first, or pass an explicit tag."
  exit 1
fi

export MSYS_NO_PATHCONV=1
aws() { TF_ACCOUNT_ENV="$env_file" docker compose run --rm -T aws "$@"; }

account_id="$(aws sts get-caller-identity --query Account --output text | tr -d '\r')"
registry="$account_id.dkr.ecr.us-east-1.amazonaws.com"
aws ecr get-login-password --region us-east-1 | tr -d '\r' | docker login --username AWS --password-stdin "$registry"

for service in $services; do
  image="$registry/crowdflow/$service:$tag"
  # ECR tags are immutable: an already pushed tag is never overwritten.
  if aws ecr describe-images --repository-name "crowdflow/$service" --image-ids "imageTag=$tag" >/dev/null 2>&1; then
    echo "$image already exists, skipping"
    continue
  fi
  if [[ "$service" == web ]]; then
    # A production build calls the API on its own origin: the same API Gateway serves both.
    docker build -f ../../apps/web/Dockerfile -t "$image" ../..
  else
    docker build -f "../../services/$service/Dockerfile" -t "$image" ../../services
  fi
  docker push "$image"
done

echo
echo "Pushed tag $tag. Deploy it with:  ./tf.sh $account apply -var image_tag=$tag -var web_image_tag=$tag"

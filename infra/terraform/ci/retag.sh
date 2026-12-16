#!/usr/bin/env bash
# Gives the images that were not rebuilt the tag of this deployment, pointing at the manifest that is
# deployed now. ECR copies no layers: it only adds a tag. Every service of a deployment then carries the
# same tag, and only the services whose code changed were built.
#
# Usage (from infra/terraform):  ci/retag.sh <new tag> <JSON list of the images that were built>
# Reads the deployed tags from TF_VAR_image_tag and TF_VAR_web_image_tag (exported by ci/init.sh).
set -euo pipefail

new_tag="${1:?Usage: ci/retag.sh <new tag> <built JSON list>}"
built="${2:-[]}"

for service in auth venue web; do
  if jq -e --arg s "$service" 'index($s) != null' <<< "$built" > /dev/null; then
    echo "$service: built in this run"
    continue
  fi

  repository="crowdflow/$service"
  if aws ecr describe-images --repository-name "$repository" --image-ids "imageTag=$new_tag" > /dev/null 2>&1; then
    echo "$service: $new_tag already exists"
    continue
  fi

  if [[ "$service" == web ]]; then current="${TF_VAR_web_image_tag:-}"; else current="${TF_VAR_image_tag:-}"; fi
  if [[ -z "$current" ]]; then
    echo "::error::$service has no deployed image to retag (first deployment?). Run the Deploy workflow by hand: it builds every image."
    exit 1
  fi

  manifest="$(aws ecr batch-get-image --repository-name "$repository" --image-ids "imageTag=$current" \
    --query 'images[0].imageManifest' --output text)"
  if [[ -z "$manifest" || "$manifest" == "None" ]]; then
    echo "::error::$repository:$current not found in ECR"
    exit 1
  fi
  aws ecr put-image --repository-name "$repository" --image-tag "$new_tag" --image-manifest "$manifest" > /dev/null
  echo "$service: $current -> $new_tag (retagged, not rebuilt)"
done

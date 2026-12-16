#!/usr/bin/env bash
# Creates a GitHub Release for every release in the plan and asks deploy.yaml to deploy it.
#
# usage: create-github-releases.sh <release-plan-json>
# env:   GH_TOKEN, GH_REPO (for the gh CLI), GITHUB_SHA (the commit to tag)
set -euo pipefail

release_plan=$1

# Creates the release unless it exists, so a re-run of the job does not fail on earlier releases.
# Only lists the changes since the service's previous release.
create_release_if_missing() {
  local service=$1 version=$2 tag=$3 previous_version=$4

  if gh release view "$tag" > /dev/null 2>&1; then
    return
  fi

  local release_notes_args=()
  if [ -n "$previous_version" ]; then
    release_notes_args=(--notes-start-tag "$service/v$previous_version")
  fi
  gh release create "$tag" --target "$GITHUB_SHA" --title "$service $version" \
    --generate-notes "${release_notes_args[@]}"
}

# deploy.yaml waits for approval on the `production` environment before it deploys.
request_deployment() {
  local service=$1 version=$2
  gh workflow run deploy.yaml -f service="$service" -f version="$version"
}

# One tab-separated line per release: service, version, tag, previous version (empty for a first release).
jq -r '.releases[] | [.service, .version, .tag, (.previous // "")] | @tsv' <<< "$release_plan" |
while IFS=$'\t' read -r service version tag previous_version; do
  create_release_if_missing "$service" "$version" "$tag" "$previous_version"
  request_deployment "$service" "$version"
done

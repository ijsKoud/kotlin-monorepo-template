#!/usr/bin/env bash
# Commits the changes in a homelab-gitops checkout as the GitHub App and pushes them.
# Run it inside the checkout.
#
# usage: push-gitops-commit.sh <commit-message>
# env:   GH_TOKEN (the app token), BOT_NAME (e.g. versioning-release-bot[bot])
# Writes GITOPS_COMMIT (the commit Argo CD must sync to) to $GITHUB_ENV.
set -euo pipefail

commit_message=$1

# The numeric id in the email makes GitHub link the commits to the app.
configure_bot_identity() {
  local bot_id
  bot_id=$(gh api "/users/$BOT_NAME" --jq .id)
  git config user.name "$BOT_NAME"
  git config user.email "$bot_id+$BOT_NAME@users.noreply.github.com"
}

# Other services may push at the same time: when a push is rejected, pull their commits and try again.
push_with_retries() {
  local attempt
  for attempt in 1 2 3; do
    if git push; then
      return
    fi
    git pull --rebase
  done
  echo "::error::could not push to homelab-gitops after 3 attempts"
  exit 1
}

configure_bot_identity
git add -A

if git diff --staged --quiet; then
  echo "gitops already references $IMAGE_WITH_DIGEST, nothing to commit"
else
  git commit -m "$commit_message"
  push_with_retries
fi

echo "GITOPS_COMMIT=$(git rev-parse HEAD)" >> "$GITHUB_ENV"

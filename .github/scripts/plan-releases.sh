#!/usr/bin/env bash
# Works out which services to release and writes the plan for the build and release jobs.
#
# usage: plan-releases.sh <release-tool> <project-graph>
# Writes plan_json, build_matrix and has_releases to $GITHUB_OUTPUT.
set -euo pipefail

release_tool=$1
project_graph=$2

# plan.json looks like {"releases":[{"service":"hello","version":"0.2.0","tag":"hello/v0.2.0", ...}]}
"$release_tool" plan --graph "$project_graph" > plan.json
cat plan.json

plan_json=$(cat plan.json)
# One build matrix entry per release; each entry becomes matrix.service, matrix.version, ...
build_matrix=$(jq -c '{include: .releases}' plan.json)
# "false" skips the build and release jobs when nothing needs releasing.
has_releases=$(jq '.releases | length > 0' plan.json)

{
  echo "plan_json=$plan_json"
  echo "build_matrix=$build_matrix"
  echo "has_releases=$has_releases"
} >> "$GITHUB_OUTPUT"

#!/usr/bin/env bash
# Builds and tests the projects a pull request touches, and everything that depends on them.
#
# usage: build-affected-projects.sh <release-tool> <project-graph> <base-branch>
set -euo pipefail

release_tool=$1
project_graph=$2
base_branch=$3

# The release tool prints one Gradle task per affected project, e.g. ":apps:hello:build".
gradle_tasks=$("$release_tool" affected --graph "$project_graph" --base "$base_branch" | xargs)

if [ -z "$gradle_tasks" ]; then
  echo "No projects are affected, nothing to build"
  exit 0
fi

echo "Building: $gradle_tasks"
# --continue keeps going after a failing project, so every project reports its tests and coverage.
./gradlew --continue $gradle_tasks

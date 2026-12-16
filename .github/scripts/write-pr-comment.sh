#!/usr/bin/env bash
# Writes the pull request comment: the release preview followed by the coverage table.
#
# usage: write-pr-comment.sh <release-tool> <project-graph> <base-branch> <pr-title> <tests-passed> <comment-file>
#   tests-passed  "true" or "false"
# Reads the coverage minimums from .github/pr-checks.yaml (0, which only reports, when the file is missing).
# Writes coverage_minimum_met=true|false to $GITHUB_OUTPUT; the script itself succeeds either way.
set -euo pipefail

release_tool=$1
project_graph=$2
base_branch=$3
pr_title=$4
tests_passed=$5
comment_file=$6

config_file=.github/pr-checks.yaml
min_line_coverage=0
min_branch_coverage=0
if [ -f "$config_file" ]; then
  min_line_coverage=$(yq '.coverage.min_line // 0' "$config_file")
  min_branch_coverage=$(yq '.coverage.min_branch // 0' "$config_file")
fi

"$release_tool" plan --graph "$project_graph" --format markdown \
  --pr-title "$pr_title" --pr-base "$base_branch" > "$comment_file"
echo >> "$comment_file"

# The coverage command exits with 2 when a project is below a minimum (the comment is written either way)
# and with 1 when it crashes.
coverage_exit_code=0
"$release_tool" coverage --graph "$project_graph" --base "$base_branch" \
  --min-line "$min_line_coverage" --min-branch "$min_branch_coverage" \
  --tests-passed "$tests_passed" >> "$comment_file" || coverage_exit_code=$?

case $coverage_exit_code in
  0) coverage_minimum_met=true ;;
  2) coverage_minimum_met=false ;;
  *) exit "$coverage_exit_code" ;;
esac

echo "coverage_minimum_met=$coverage_minimum_met" >> "$GITHUB_OUTPUT"

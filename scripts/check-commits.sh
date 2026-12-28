#!/bin/sh
# Applies the commit-msg hook to existing commits: scripts/check-commits.sh <rev-range>
set -eu
hook="$(dirname "$0")/../.githooks/commit-msg"
message=$(mktemp)
trap 'rm -f "$message"' EXIT
failures=0
for commit in $(git rev-list --no-merges "$1"); do
  git log -1 --format=%B "$commit" >"$message"
  if ! GIT_AUTHOR_NAME=$(git log -1 --format=%an "$commit") \
    GIT_AUTHOR_EMAIL=$(git log -1 --format=%ae "$commit") \
    GIT_COMMITTER_NAME=$(git log -1 --format=%cn "$commit") \
    GIT_COMMITTER_EMAIL=$(git log -1 --format=%ce "$commit") \
    "$hook" "$message"; then
    echo "rejected commit: $commit" >&2
    failures=1
  fi
done
exit "$failures"

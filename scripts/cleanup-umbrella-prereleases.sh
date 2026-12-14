#!/usr/bin/env bash
# Deletes umbrella pre-releases that nothing should depend on any more.
#
# A pre-release is published by umbrella.yml when it runs from a branch other than develop, so an
# iOS branch can build against Kotlin that is still in review. It is deleted, with its tag, when both
# hold:
#   - the Android branch it was built from no longer exists (merged or abandoned), and
#   - it is older than MIN_AGE_DAYS, which gives the iOS branch time to move to a release built from
#     develop after the Android branch merges.
# The branch name is read from the release notes ("Built from <branch> at <sha>"), since the version
# only carries a lossy slug of it. A pre-release whose notes do not say, or whose branch cannot be
# checked, is kept. Releases built from develop are never touched.
#
# Needs gh, with GH_TOKEN allowed to delete releases and tags in the umbrella repository.
# DRY_RUN=true prints what it would delete.

set -euo pipefail

UMBRELLA_REPO="${UMBRELLA_REPO:-HedvigInsurance/umbrella}"
ANDROID_REPO="${ANDROID_REPO:-HedvigInsurance/android}"
MIN_AGE_DAYS="${MIN_AGE_DAYS:-14}"
DRY_RUN="${DRY_RUN:-false}"

# One line per pre-release: tag, age in whole days, source branch (empty when the notes do not say).
PRERELEASES="$(gh api "repos/$UMBRELLA_REPO/releases?per_page=100" --paginate --jq '
  .[] | select(.prerelease) | [
    .tag_name,
    ((now - (.created_at | fromdateiso8601)) / 86400 | floor),
    ((.body // "") | capture("^Built from (?<branch>\\S+) at ")? | .branch) // ""
  ] | @tsv')"

if [[ -z "$PRERELEASES" ]]; then
  echo "No pre-releases in $UMBRELLA_REPO."
  exit 0
fi

while IFS=$'\t' read -r TAG AGE_DAYS BRANCH; do
  if [[ -z "$BRANCH" ]]; then
    echo "keep   $TAG: its notes do not name a source branch"
    continue
  fi
  if [[ "$AGE_DAYS" -lt "$MIN_AGE_DAYS" ]]; then
    echo "keep   $TAG: $AGE_DAYS days old, under $MIN_AGE_DAYS"
    continue
  fi
  # Only GitHub's "Branch not found" counts as gone: a rate limit, an outage or a repository this
  # token cannot see (a plain "Not Found") must not delete anything.
  if LOOKUP="$(gh api "repos/$ANDROID_REPO/branches/$BRANCH" --jq .name 2>&1)"; then
    echo "keep   $TAG: branch $BRANCH still exists"
    continue
  elif [[ "$LOOKUP" != *"Branch not found"* ]]; then
    echo "keep   $TAG: could not check branch $BRANCH ($LOOKUP)"
    continue
  fi
  if [[ "$DRY_RUN" == "true" ]]; then
    echo "delete $TAG: branch $BRANCH is gone, $AGE_DAYS days old (dry run, nothing deleted)"
  else
    echo "delete $TAG: branch $BRANCH is gone, $AGE_DAYS days old"
    gh release delete "$TAG" --repo "$UMBRELLA_REPO" --cleanup-tag --yes
  fi
done <<< "$PRERELEASES"

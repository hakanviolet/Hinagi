#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# The last step of .github/workflows/firefox.yml, and with "ios" of firefox-ios.yml. Turns what the job "move" has left
# into a pull request or an issue.
set -euo pipefail

if [ "${1:-}" = ios ]; then
    firefox="Firefox for iOS" branches=ios-firefox- workflow=firefox-ios.yml
    # Mozilla only writes these for the first of each.
    notes="https://www.mozilla.org/firefox/ios/${VERSION%%.*}.0/releasenotes/"
    publish="TestFlight" publisher=testflight.yml
else
    firefox="Firefox" branches=firefox- workflow=firefox.yml
    notes="https://www.mozilla.org/firefox/android/$VERSION/releasenotes/"
    publish="Release" publisher=release.yml
fi
me="github-actions[bot]"
branch="$branches$VERSION"
page="$GITHUB_SERVER_URL/$GITHUB_REPOSITORY"
run="$page/actions/runs/$GITHUB_RUN_ID"

if git fetch --quiet --depth=1 origin "refs/heads/$branch" 2> /dev/null &&
    [ "$(git log -1 --format=%an FETCH_HEAD)" != "$me" ]; then
    echo "::error::Somebody has worked on the branch $branch. Delete it to start over."
    exit 1
fi

if [ -f "$RUNNER_TEMP/move.patch" ]; then
    git apply --index "$RUNNER_TEMP/move.patch"
    git -c user.name="$me" -c user.email="41898282+github-actions[bot]@users.noreply.github.com" \
        commit --quiet --message "Move to $firefox $VERSION"
    git push --quiet --force origin "HEAD:refs/heads/$branch"
fi

# What was said while patching, compiling and testing. Every line starts with the time.
jobs=$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/jobs?per_page=100" \
    --jq '.jobs[] | select(.name == "move" or .conclusion == "failure") | .id')
log=$(for job in $jobs; do gh api "repos/$GITHUB_REPOSITORY/actions/jobs/$job/logs" | sed 's/^[^ ]* //' || true; done)
excerpt() { grep -E "$1" <<< "$log" | head -60 || true; }

if [ "$RESULT" = success ]; then
    merged=$(excerpt '^merged: ' | sed 's/^merged: \(.*\)/- `\1`/')
    {
        echo "Moves Hinagi to [$firefox $VERSION]($notes). The patches fit and [Hinagi's tests pass]($run)."
        if [ -n "$merged" ]; then
            printf '\nMozilla has changed these files in other places than Hinagi. Both changes are in:\n\n%s\n' "$merged"
        fi
        printf '\nTo bring it out, merge this and choose [Actions → %s](%s) → Run workflow.\n' \
            "$publish" "$page/actions/workflows/$publisher"
    } > body.md
    if gh pr create --head "$branch" --base main --title "Move to $firefox $VERSION" --body-file body.md; then
        others=$(gh pr list --state open --json headRefName --jq ".[].headRefName | select(startswith(\"$branches\"))")
        for other in $others; do
            [ "$other" = "$branch" ] ||
                gh pr close "$other" --delete-branch --comment "$firefox $VERSION takes the place of this version."
        done
        exit
    fi
    printf '\n[Open the pull request](%s)\n\nGitHub lets this workflow open it by itself once *Settings → Actions → General → Allow GitHub Actions to create and approve pull requests* is on.\n' \
        "$page/compare/main...$branch?expand=1" >> body.md
    title="$firefox $VERSION is ready"
else
    {
        echo "[$firefox $VERSION]($notes) is out, but Hinagi cannot move to it without help. [This run]($run) tells more."
        printf '\n```\n%s\n```\n' "$(excerpt '^(does not fit: |merged: |e: |FAILURE: |Execution failed|error: |brand\.py: |[A-Za-z]+Error: |##\[error\])|(^| )FAILED$')"
        if [ -f "$RUNNER_TEMP/move.patch" ]; then
            printf '\nThe patches fit. They are in the branch `%s`.\n' "$branch"
        fi
        printf '\nIf it was only the network, choose [Actions → %s](%s) → Run workflow to try again.\n' \
            "$firefox" "$page/actions/workflows/$workflow"
    } > body.md
    title="$firefox $VERSION needs work"
fi

issue=$(gh issue list --state open --limit 200 --json number,title |
    TITLE=$title python3 -c "import json, os, sys; print(*[i['number'] for i in json.load(sys.stdin) if i['title'] == os.environ['TITLE']][:1])")
if [ -n "$issue" ]; then
    gh issue comment "$issue" --body-file body.md
else
    gh issue create --title "$title" --body-file body.md
fi

#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# The last step of .github/workflows/firefox.yml. Turns what the job "move" has left into a pull request or an issue.
set -euo pipefail

me="github-actions[bot]"
branch="firefox-$VERSION"
page="$GITHUB_SERVER_URL/$GITHUB_REPOSITORY"
run="$page/actions/runs/$GITHUB_RUN_ID"
notes="https://www.mozilla.org/firefox/android/$VERSION/releasenotes/"

if git fetch --quiet --depth=1 origin "refs/heads/$branch" 2> /dev/null &&
    [ "$(git log -1 --format=%an FETCH_HEAD)" != "$me" ]; then
    echo "::error::Somebody has worked on the branch $branch. Delete it to start over."
    exit 1
fi

if [ -f "$RUNNER_TEMP/move.patch" ]; then
    git apply --index "$RUNNER_TEMP/move.patch"
    git -c user.name="$me" -c user.email="41898282+github-actions[bot]@users.noreply.github.com" \
        commit --quiet --message "Move to Firefox $VERSION"
    git push --quiet --force origin "HEAD:refs/heads/$branch"
fi

# What was said while patching, compiling and testing. Every line starts with the time.
job=$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/jobs" --jq '[.jobs[] | select(.name == "move")][0].id')
log=$(gh api "repos/$GITHUB_REPOSITORY/actions/jobs/$job/logs" | sed 's/^[^ ]* //' || true)
excerpt() { grep -E "$1" <<< "$log" | head -60 || true; }

if [ "$RESULT" = success ]; then
    merged=$(excerpt '^merged: ' | sed 's/^merged: \(.*\)/- `\1`/')
    {
        echo "Moves Hinagi to [Firefox $VERSION]($notes). The patches fit and [Hinagi's tests pass]($run)."
        if [ -n "$merged" ]; then
            printf '\nMozilla has changed these files in other places than Hinagi. Both changes are in:\n\n%s\n' "$merged"
        fi
        printf '\nTo bring it out, merge this and choose [Actions → Release](%s) → Run workflow.\n' "$page/actions/workflows/release.yml"
    } > body.md
    if gh pr create --head "$branch" --base main --title "Move to Firefox $VERSION" --body-file body.md; then
        others=$(gh pr list --state open --json headRefName --jq '.[].headRefName | select(startswith("firefox-"))')
        for other in $others; do
            [ "$other" = "$branch" ] ||
                gh pr close "$other" --delete-branch --comment "Firefox $VERSION takes the place of this version."
        done
        exit
    fi
    printf '\n[Open the pull request](%s)\n\nGitHub lets this workflow open it by itself once *Settings → Actions → General → Allow GitHub Actions to create and approve pull requests* is on.\n' \
        "$page/compare/main...$branch?expand=1" >> body.md
    title="Firefox $VERSION is ready"
else
    {
        echo "[Firefox $VERSION]($notes) is out, but Hinagi cannot move to it without help. [This run]($run) tells more."
        printf '\n```\n%s\n```\n' "$(excerpt '^(does not fit: |merged: |e: |FAILURE: |Execution failed|error: |##\[error\])|(^| )FAILED$')"
        if [ -f "$RUNNER_TEMP/move.patch" ]; then
            printf '\nThe patches fit. They are in the branch `%s`.\n' "$branch"
        fi
        printf '\nIf it was only the network, choose [Actions → Firefox](%s) → Run workflow to try again.\n' "$page/actions/workflows/firefox.yml"
    } > body.md
    title="Firefox $VERSION needs work"
fi

issue=$(gh issue list --state open --limit 200 --json number,title |
    TITLE=$title python3 -c "import json, os, sys; print(*[i['number'] for i in json.load(sys.stdin) if i['title'] == os.environ['TITLE']][:1])")
if [ -n "$issue" ]; then
    gh issue comment "$issue" --body-file body.md
else
    gh issue create --title "$title" --body-file body.md
fi

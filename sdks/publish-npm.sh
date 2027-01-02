#!/usr/bin/env bash
#
# Builds, checks and publishes the ByteChef SDK packages to npm.
#
# Usage: sdks/publish-npm.sh [--dry-run] [--any-commit] [package...]
#
# Packages: embedded, chat, embedded-api, workflow-api, app, create-app. Without any, all six are handled.
#
# A package whose version is already on npm is skipped, so set the new version in its package.json (merged to master)
# and run the script for all packages: only the bumped ones are published.

set -euo pipefail

ALL_PACKAGES="embedded chat embedded-api workflow-api app create-app"
UPSTREAM_REPOSITORY="bytechefhq/bytechef"

SDKS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPOSITORY_DIR="$(cd "$SDKS_DIR/.." && pwd)"

dry_run=false
any_commit=false
packages=""

usage() {
    sed -n '3,10p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
    echo
    echo "Options:"
    echo "  --dry-run     Run every check and build, then 'npm publish --dry-run' instead of publishing"
    echo "  --any-commit  Allow publishing from a commit that is not the tip of $UPSTREAM_REPOSITORY master"
}

fail() {
    echo "error: $*" >&2

    exit 1
}

step() {
    echo
    echo "==> $*"
}

# Prints "<package directory> <directory to run npm ci in>" for a package name.
package_directories() {
    case "$1" in
        embedded) echo "frontend/embedded/library frontend/embedded" ;;
        chat) echo "frontend/automation/chat/library frontend/automation/chat" ;;
        embedded-api) echo "api/typescript api/typescript" ;;
        workflow-api) echo "backend/typescript/workflow-api backend/typescript/workflow-api" ;;
        app) echo "frontend/automation/app/library frontend/automation/app" ;;
        create-app) echo "frontend/automation/app/create frontend/automation/app" ;;
        *) return 1 ;;
    esac
}

# Runs the same checks as CI, plus the ones CI does not run, for a package.
run_checks() {
    local package="$1"

    case "$package" in
        embedded)
            npm run lint
            npm run typecheck
            npm run test -- --run
            ;;
        chat)
            npm run lint
            npm run test -- --run
            ;;
        embedded-api)
            npm run typecheck
            ;;
        workflow-api)
            npm run check:examples
            ;;
        app)
            npm run check
            ;;
        create-app)
            npm run test
            ;;
    esac
}

check_commit() {
    local remote=""
    local remote_name

    for remote_name in $(git -C "$REPOSITORY_DIR" remote); do
        if git -C "$REPOSITORY_DIR" remote get-url "$remote_name" | grep -q "github.com[:/]$UPSTREAM_REPOSITORY\(\.git\)\{0,1\}$"; then
            remote="$remote_name"

            break
        fi
    done

    if [ -z "$remote" ]; then
        fail "no git remote points to $UPSTREAM_REPOSITORY. Add one, or pass --any-commit."
    fi

    git -C "$REPOSITORY_DIR" fetch --quiet "$remote" master

    local head_commit
    local master_commit

    head_commit="$(git -C "$REPOSITORY_DIR" rev-parse HEAD)"
    master_commit="$(git -C "$REPOSITORY_DIR" rev-parse "$remote/master")"

    if [ "$head_commit" != "$master_commit" ]; then
        fail "HEAD ($(git -C "$REPOSITORY_DIR" rev-parse --short HEAD)) is not the tip of $remote/master" \
            "($(git -C "$REPOSITORY_DIR" rev-parse --short "$remote/master")). npm takes each package's README from" \
            "the checkout, so publish from master: 'git switch --detach $remote/master', or pass --any-commit."
    fi
}

for argument in "$@"; do
    case "$argument" in
        --dry-run) dry_run=true ;;
        --any-commit) any_commit=true ;;
        -h | --help)
            usage

            exit 0
            ;;
        -*) fail "unknown option '$argument'. Run with --help for usage." ;;
        *)
            package_directories "$argument" > /dev/null || fail "unknown package '$argument'. Packages: $ALL_PACKAGES"
            packages="$packages $argument"
            ;;
    esac
done

if [ -z "$packages" ]; then
    packages="$ALL_PACKAGES"
fi

step "Checking the checkout"

if [ -n "$(git -C "$REPOSITORY_DIR" status --porcelain -- sdks)" ]; then
    git -C "$REPOSITORY_DIR" status --short -- sdks

    fail "sdks/ has uncommitted changes. Publish from a clean checkout."
fi

if [ "$any_commit" = true ]; then
    echo "Skipping the master check (--any-commit)"
else
    check_commit
fi

echo "Publishing from $(git -C "$REPOSITORY_DIR" log --oneline -1)"

if [ "$dry_run" = false ]; then
    npm_user="$(npm whoami 2> /dev/null)" || fail "not logged in to npm. Run 'npm login' first."

    echo "Logged in to npm as $npm_user"
fi

published=""
skipped=""

for package in $packages; do
    read -r package_dir install_dir <<< "$(package_directories "$package")"

    package_path="$SDKS_DIR/$package_dir"
    name="$(node -p "require('$package_path/package.json').name")"
    version="$(node -p "require('$package_path/package.json').version")"

    step "$name@$version"

    if [ "$(npm view "$name@$version" version 2> /dev/null)" = "$version" ]; then
        echo "$name@$version is already on npm, skipping. Set a new version in sdks/$package_dir/package.json to publish it."

        skipped="$skipped $name@$version"

        continue
    fi

    echo "Installing dependencies in sdks/$install_dir"
    (cd "$SDKS_DIR/$install_dir" && npm ci --no-audit --no-fund)

    echo "Running checks"
    (cd "$package_path" && run_checks "$package")

    echo "Building"
    rm -rf "$package_path/dist"
    (cd "$package_path" && npm run build --if-present)

    if [ "$dry_run" = true ]; then
        (cd "$package_path" && npm publish --dry-run)
    else
        (cd "$package_path" && npm publish)
    fi

    published="$published $name@$version"
done

step "Summary"

if [ "$dry_run" = true ]; then
    echo "Would publish:${published:- nothing}"
else
    echo "Published:${published:- nothing}"
fi

echo "Already on npm:${skipped:- nothing}"

if [ "$dry_run" = false ] && [ -n "$published" ]; then
    echo
    echo "npm checks new versions before listing them, so they can take a few minutes to appear in 'npm view'."
fi

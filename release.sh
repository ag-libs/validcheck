#!/usr/bin/env bash
# Cut a ValidCheck release.
#
# Usage:
#   ./release.sh                 # next patch after the latest release tag (e.g. 0.11.0 -> 0.11.1)
#   ./release.sh <version>       # an explicit version, e.g. 0.12.0
#   ./release.sh --dry-run [...] # show the version bump and revert it; no commit or tag
#
# Bumps the version in README.md, then commits, tags and pushes after confirmation. Pushing the
# tag triggers .github/workflows/release.yml, which signs and publishes to Maven Central, so no
# credentials are needed locally. The POM version never changes; CI stamps it from the tag.
set -euo pipefail

die() {
  echo "release: $*" >&2
  exit 1
}

confirm() {
  local reply
  printf '%s [y/N] ' "$1"
  read -r reply || reply=""
  [[ "$reply" =~ ^([yY]|[yY][eE][sS])$ ]]
}

print_next_steps() {
  echo "To publish $1:"
  echo "  git push --atomic origin main $1"
  echo "To undo it, while the release commit is the latest:"
  echo "  git tag -d $1 && git reset --keep HEAD~1"
}

dry_run=0
version=""
for arg in "$@"; do
  case "$arg" in
    --dry-run) dry_run=1 ;;
    -*) die "unknown option '$arg'" ;;
    *)
      [ -z "$version" ] || die "more than one version given: '$version' and '$arg'"
      version="$arg"
      ;;
  esac
done

cd "$(dirname "${BASH_SOURCE[0]}")"

# Preconditions: fail before any edit, commit or tag exists. The tag must reach the repository that
# has the release workflow and secrets, not a fork.
[[ "$(git remote get-url origin)" =~ [:/]ag-libs/validcheck(\.git)?$ ]] \
  || die "origin is not ag-libs/validcheck"
branch="$(git rev-parse --abbrev-ref HEAD)"
[ "$branch" = "main" ] || die "must release from 'main' (currently on '$branch')"
git diff --quiet HEAD || die "working tree has uncommitted changes"

git fetch --quiet --tags origin main || die "cannot fetch origin/main"
read -r behind ahead < <(git rev-list --left-right --count origin/main...HEAD)
pending="$(git tag --points-at HEAD --list 'v*' | sed -n '1p')"
if [ "$ahead" -gt 0 ] && [ -n "$pending" ]; then
  print_next_steps "$pending" >&2
  die "${pending} is tagged but not pushed"
fi
[ "$ahead" -eq 0 ] || die "main has ${ahead} commit(s) not on origin: push them and let CI pass first"
[ "$behind" -eq 0 ] || die "main is ${behind} commit(s) behind origin: pull first"

if [ -z "$version" ]; then
  latest="$(git tag --list 'v*' --sort=-v:refname | sed -n '1p')"
  [[ "$latest" =~ ^v([0-9]+\.[0-9]+)\.([0-9]+)$ ]] \
    || die "latest tag '$latest' is not vx.y.z: pass an explicit version"
  version="${BASH_REMATCH[1]}.$((BASH_REMATCH[2] + 1))"
fi
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "invalid version '$version': expected x.y.z"
tag="v${version}"

if git rev-parse -q --verify "refs/tags/${tag}" >/dev/null; then
  die "tag ${tag} already exists"
fi

sed -i.bak -E \
  -e "/<artifactId>validcheck<\/artifactId>/{n;s#<version>[^<]*</version>#<version>${version}</version>#;}" \
  -e "s#(io\.github\.ag-libs\.validcheck:validcheck:)[0-9]+\.[0-9]+\.[0-9]+#\1${version}#" \
  README.md
rm README.md.bak

# Both install snippets must show the new version, or the README changed shape.
[ "$(grep -cF "$version" README.md)" -eq 2 ] || {
  git checkout -- README.md
  die "expected 2 version snippets in README.md: update the patterns in this script"
}

echo "Version bump for ${tag}:"
git --no-pager diff -- README.md

if [ "$dry_run" -eq 1 ]; then
  git checkout -- README.md
  echo "Dry run: reverted README.md; no commit or tag made."
  exit 0
fi

if ! confirm "Commit this bump and create tag ${tag}?"; then
  git checkout -- README.md
  die "aborted: reverted README.md; no commit or tag made"
fi
git commit --quiet -m "release: ${version}" -- README.md
git tag "$tag"

if ! confirm "Push main and ${tag} to publish the release?"; then
  echo "Not pushed."
  print_next_steps "$tag"
  exit 0
fi
git push --atomic origin main "$tag" || {
  print_next_steps "$tag" >&2
  die "push failed"
}
echo "Follow the release: https://github.com/ag-libs/validcheck/actions/workflows/release.yml"

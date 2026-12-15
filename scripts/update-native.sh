#!/usr/bin/env bash
# Update the vendored upstream simdjson checkout, bump the pin in
# build.gradle.kts, rebuild the native library and run the test suite.
#
# Usage: ./scripts/update-native.sh [git-ref]
#   git-ref: tag, branch, or commit sha. Defaults to the latest v* tag.
set -euo pipefail

cd "$(dirname "$0")/.."

REF="${1:-}"
VENDOR="vendor/simdjson"
REMOTE="https://github.com/simdjson/simdjson.git"

if [ ! -d "$VENDOR/.git" ]; then
  ./gradlew -q fetchSimdjson
fi

if [ -z "$REF" ]; then
  REF=$(git ls-remote --tags --sort=-v:refname --refs "$REMOTE" 'v*' \
    | head -n 1 | sed 's|.*refs/tags/||')
  if [ -z "$REF" ]; then
    REF="main"
  fi
fi

# Resolve locally when possible (works offline and for already-fetched commits);
# otherwise fetch just that ref shallowly.
if git -C "$VENDOR" rev-parse --verify --quiet "$REF^{commit}" >/dev/null; then
  git -C "$VENDOR" checkout --quiet "$REF"
else
  git -C "$VENDOR" fetch --quiet --depth 1 origin "$REF"
  git -C "$VENDOR" checkout --quiet FETCH_HEAD
fi

NEW_REV=$(git -C "$VENDOR" rev-parse --short HEAD)
NEW_VERSION=$(grep -m1 '#define SIMDJSON_VERSION ' "$VENDOR/singleheader/simdjson.h" \
  | sed -E 's/.*"([^"]+)".*/\1/')

if [ -z "$NEW_VERSION" ]; then
  echo "error: could not read SIMDJSON_VERSION from $VENDOR/singleheader/simdjson.h" >&2
  exit 1
fi

perl -pi -e "s/^val simdjsonRev = \"[^\"]+\"/val simdjsonRev = \"$NEW_REV\"/" build.gradle.kts
perl -pi -e "s/^val simdjsonVersion = \"[^\"]+\"/val simdjsonVersion = \"$NEW_VERSION\"/" build.gradle.kts

echo "simdjson $NEW_VERSION ($NEW_REV) pinned in build.gradle.kts"

./gradlew -q buildNative
./gradlew -q test

echo "native updated: build/native/$(cd build/native && ls libsimdjson_ffi.*)"

#!/usr/bin/env bash
set -euo pipefail

# Pinned upstream simdjson revision used as the native baseline.
REV=a84b977

cd "$(dirname "$0")/.."
mkdir -p vendor
if [ ! -d vendor/simdjson/singleheader ]; then
  rm -rf vendor/simdjson
  git clone -q https://github.com/simdjson/simdjson.git vendor/simdjson
  git -C vendor/simdjson checkout -q "$REV"
fi

echo "simdjson $(git -C vendor/simdjson rev-parse --short HEAD) ready"

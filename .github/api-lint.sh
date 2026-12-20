#!/usr/bin/env bash
# Lints the API description that OpenApiSpecTest writes (build/openapi/openapi.json) with Spectral
# and the rules of .spectral.yaml. A warning fails. A step of `./gradlew build` (apiLint), after the
# tests that write the description.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

spec=build/openapi/openapi.json
if [ ! -f "$spec" ]; then
  echo "api-lint: $spec is missing; run ./gradlew test first." >&2
  exit 1
fi

frontend/node_modules/.bin/spectral lint "$spec" --ruleset .spectral.yaml --fail-severity=warn

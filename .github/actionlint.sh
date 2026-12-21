#!/usr/bin/env bash
# Lints the GitHub workflows (actionlint): syntax, keys, expressions (${{ }}), `needs`, inputs of
# actions and, when shellcheck is installed, the shell in `run:`. Complements the OPA policies of
# .github/policy.sh, which check rules, not the workflow language. Needs actionlint
# (.devcontainer/install-actionlint.sh).
set -euo pipefail
cd "$(dirname "$0")/.."
actionlint -color .github/workflows/*.yml

#!/usr/bin/env bash
# Checks the configuration files against the OPA policies in policy/ (Conftest): the workflows
# (permissions, pull_request_target, actions pinned to a commit, secrets), the Dockerfile (base image by
# digest, no root) and fly.toml (HTTPS only, health check). First the tests of the policies
# themselves, then the files. Needs Conftest (.devcontainer/install-conftest.sh).
set -euo pipefail
cd "$(dirname "$0")/.."
conftest verify --policy policy
conftest test --policy policy --namespace workflow .github/workflows/*.yml
conftest test --policy policy --namespace dockerfile Dockerfile .github/dast/Dockerfile .github/iast/Dockerfile
conftest test --policy policy --namespace fly fly.toml

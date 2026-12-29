#!/usr/bin/env bash
# Installs what the devcontainer features don't: the Node version pinned in
# .node-version, pnpm, flyctl, gitleaks, typos, Vale, Trivy, Conftest, actionlint, shellcheck, lychee, Chromium, WebKit and habit-hooks.
set -eo pipefail

# Node: switch the node feature's nvm to the pinned version. Global packages
# installed by features (Claude Code) are carried over to it.
source "$NVM_DIR/nvm.sh"
wanted="$(tr -d '[:space:]' < .node-version)"
if [ "$(nvm version "$wanted")" = "N/A" ]; then
  nvm install "$wanted" --reinstall-packages-from=current
fi
nvm alias default "$wanted"
nvm use default

# pnpm: any version will do; it switches to the one pinned in package.json's
# packageManager field on its own.
npm install -g pnpm

# flyctl: Fly's official installer, into ~/.fly/bin (on PATH via remoteEnv).
curl -fsSL https://fly.io/install.sh | sh

# gitleaks and the pre-commit hook that blocks commits with secrets (also scanned in CI).
.devcontainer/install-gitleaks.sh "$HOME/.local/bin"
git config core.hooksPath .githooks
git config pull.rebase true
git config rebase.autoStash true

# typos: the English spell check of `./gradlew build` and the pre-commit hook (also run in CI).
.devcontainer/install-typos.sh "$HOME/.local/bin"

# Vale: the prose lint of `./gradlew build` and the pre-commit hook (also run in CI).
.devcontainer/install-vale.sh "$HOME/.local/bin"

# Trivy: scans the container image like CI does (.github/image-scan.sh).
.devcontainer/install-trivy.sh "$HOME/.local/bin"

# Conftest: the OPA policies for the configuration files like CI does (.github/policy.sh).
.devcontainer/install-conftest.sh "$HOME/.local/bin"

# actionlint: the linter for the workflows like CI does it (.github/actionlint.sh).
.devcontainer/install-actionlint.sh "$HOME/.local/bin"

# Shell scripts: the linter like CI does it (.github/shellcheck.sh).
.devcontainer/install-shellcheck.sh "$HOME/.local/bin"

# lychee: the link check like CI does it (.github/links.sh).
.devcontainer/install-lychee.sh "$HOME/.local/bin"

# Chromium: renders the Mermaid diagrams of the check in .github/diagrams.sh.
.devcontainer/install-chromium.sh

# WebKit: does not start on this Ubuntu, so it runs in Playwright's image (pulled here, started once
# to check it); .githooks/pre-push runs the browser tests in it before a push. A failure only warns:
# the Docker daemon may not be up yet, and the hook says what is missing.
.devcontainer/webkit.sh check || echo "post-create: WebKit check failed; run .devcontainer/webkit.sh check again later." >&2

# habit-hooks: the smell check like CI does it (.github/smells.sh) and the pre-commit hook. Its
# venv uses the system Python, and the base image ships only python3.14-minimal without the
# standard library (no shlex), so that comes first.
sudo apt-get install -y -qq libpython3.14-stdlib
.devcontainer/install-habit-hooks.sh "$HOME/.local/bin"

# bubblewrap and socat: the sandbox in which Claude Code runs commands without its credential
# (CLAUDE_CODE_SUBPROCESS_ENV_SCRUB in .github/workflows/dependency-fix.yml).
sudo apt-get install -y -qq bubblewrap socat

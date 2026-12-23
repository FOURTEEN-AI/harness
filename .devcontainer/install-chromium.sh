#!/usr/bin/env bash
# Installs a headless Chromium for the diagram check (.github/diagrams.sh renders the Mermaid
# blocks with it). Ubuntu's own chromium package is a snap stub that does not run in a container,
# so Playwright's build goes to ~/.cache/ms-playwright, where diagrams.sh looks for it. CI runners
# have Chrome already.
set -euo pipefail

# The version of the frontend (frontend/package.json, which Dependabot updates): the browser build
# must be the one that `pnpm run e2e` expects, and a build of another version does not run there.
playwright=$(sed -n 's/.*"@playwright\/test": "\([0-9.]*\)".*/\1/p' "$(dirname "$0")/../frontend/package.json")
[ -n "$playwright" ] || { echo "chromium: no @playwright/test in frontend/package.json" >&2; exit 1; }

# Playwright does not know this Ubuntu release yet, so `--with-deps` fails and the build for 24.04
# is downloaded instead. Its validation of the host fails after the download, which is why the
# result is checked below and not the exit code.
PLAYWRIGHT_HOST_PLATFORM_OVERRIDE="ubuntu24.04-$(uname -m | sed 's/x86_64/x64/;s/aarch64/arm64/')" \
  npx --yes "playwright@$playwright" install chromium-headless-shell || true

# The libraries that the browser links against (`ldd` below lists what is still missing).
sudo apt-get install -y -qq libnspr4 libnss3 libdbus-1-3 libatk1.0-0t64 libatk-bridge2.0-0t64 \
  libatspi2.0-0t64 libx11-6 libxcomposite1 libxdamage1 libxext6 libxfixes3 libxrandr2 libgbm1 \
  libxcb1 libxkbcommon0 libasound2t64 fonts-liberation

browser="$(find "$HOME/.cache/ms-playwright" -type f \( -name chrome-headless-shell -o -name headless_shell \) -perm -u+x | sort | tail -1)"
[ -n "$browser" ] || { echo "chromium: the download failed" >&2; exit 1; }
if ldd "$browser" | grep 'not found'; then
  echo "chromium: libraries are missing" >&2
  exit 1
fi
"$browser" --no-sandbox --version

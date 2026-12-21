#!/usr/bin/env bash
# Installs shellcheck (linter for shell scripts) into the directory given as argument (default
# ~/.local/bin). Used by the `policy` job in CI and by .github/shellcheck.sh. The checksums are
# pinned here, not read from the release, so a replaced release asset fails the install.
set -euo pipefail

version=0.12.0
dir="${1:-$HOME/.local/bin}"

case "$(uname -m)" in
  x86_64) arch=x86_64 sha=11b3672390576d2dc9d7172d52d51a90f917100b07e0f840a1a96bcc6bc9294e ;;
  aarch64 | arm64) arch=aarch64 sha=67c620344c90f87fe229844d537bc45499c9e6bb93efeb136d0ccf05b6f51aed ;;
  *) echo "unsupported architecture $(uname -m)" >&2; exit 1 ;;
esac

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
curl -fsSL -o "$tmp/shellcheck.tar.gz" \
  "https://github.com/koalaman/shellcheck/releases/download/v$version/shellcheck-v$version.linux.$arch.tar.gz"
echo "$sha  $tmp/shellcheck.tar.gz" | sha256sum -c -
mkdir -p "$dir"
tar -xz -C "$dir" --strip-components=1 -f "$tmp/shellcheck.tar.gz" "shellcheck-v$version/shellcheck"

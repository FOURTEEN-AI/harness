#!/usr/bin/env bash
# Installs actionlint (linter for the GitHub workflows) into the directory given as argument
# (default ~/.local/bin). Used by the `policy` job in CI and by .github/actionlint.sh. The checksums
# are pinned here, not read from the release, so a replaced release asset fails the install.
set -euo pipefail

version=1.7.12
dir="${1:-$HOME/.local/bin}"

case "$(uname -m)" in
  x86_64) arch=amd64 sha=8aca8db96f1b94770f1b0d72b6dddcb1ebb8123cb3712530b08cc387b349a3d8 ;;
  aarch64 | arm64) arch=arm64 sha=325e971b6ba9bfa504672e29be93c24981eeb1c07576d730e9f7c8805afff0c6 ;;
  *) echo "unsupported architecture $(uname -m)" >&2; exit 1 ;;
esac

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
curl -fsSL -o "$tmp/actionlint.tar.gz" \
  "https://github.com/rhysd/actionlint/releases/download/v$version/actionlint_${version}_linux_$arch.tar.gz"
echo "$sha  $tmp/actionlint.tar.gz" | sha256sum -c -
mkdir -p "$dir"
tar -xz -C "$dir" -f "$tmp/actionlint.tar.gz" actionlint

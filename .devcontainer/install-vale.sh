#!/usr/bin/env bash
# Installs Vale (prose linter) into the directory given as argument (default ~/.local/bin). The one
# version is used by `./gradlew build` (`proseLint`), the pre-commit hook and the `build` job in CI.
# The checksums are pinned here, not read from the release, so a replaced release asset fails the
# install.
set -euo pipefail

version=3.32.0
dir="${1:-$HOME/.local/bin}"

case "$(uname -m)" in
  x86_64) arch=64-bit sha=2ef171fe912ba94b3d0c41460920140484704c78d5fcb21207b7279938124252 ;;
  aarch64 | arm64) arch=arm64 sha=5c51964e2cdac552a960603a66f08a9bc117843761dbafc579aa701390bfe7f3 ;;
  *) echo "unsupported architecture $(uname -m)" >&2; exit 1 ;;
esac

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
curl -fsSL -o "$tmp/vale.tar.gz" \
  "https://github.com/vale-cli/vale/releases/download/v$version/vale_${version}_Linux_$arch.tar.gz"
echo "$sha  $tmp/vale.tar.gz" | sha256sum -c -
mkdir -p "$dir"
tar -xz -C "$dir" -f "$tmp/vale.tar.gz" vale

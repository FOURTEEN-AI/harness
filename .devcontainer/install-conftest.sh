#!/usr/bin/env bash
# Installs Conftest (OPA policies for configuration files) into the directory given as argument
# (default ~/.local/bin). Used by the `policy` job in CI and by .github/policy.sh. The checksums are
# pinned here, not read from the release, so a replaced release asset fails the install.
set -euo pipefail

version=0.62.0
dir="${1:-$HOME/.local/bin}"

case "$(uname -m)" in
  x86_64) arch=x86_64 sha=284231908e4cf66d156e5577c3eee2f67d9f2edf2521fa2309e0df1969f871e5 ;;
  aarch64 | arm64) arch=arm64 sha=2129f630711b8b0fd8d0cee9092c8015c577c3035a2e393d3b340bb1e4e9b59f ;;
  *) echo "unsupported architecture $(uname -m)" >&2; exit 1 ;;
esac

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
curl -fsSL -o "$tmp/conftest.tar.gz" \
  "https://github.com/open-policy-agent/conftest/releases/download/v$version/conftest_${version}_Linux_$arch.tar.gz"
echo "$sha  $tmp/conftest.tar.gz" | sha256sum -c -
mkdir -p "$dir"
tar -xz -C "$dir" -f "$tmp/conftest.tar.gz" conftest

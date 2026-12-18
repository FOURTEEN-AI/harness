#!/usr/bin/env bash
# Runs the Playwright tests in WebKit (or Firefox) on this devcontainer, which is Ubuntu 26.04: the
# browser builds of Playwright 1.56.1 are made for Ubuntu 24.04 and do not start here (ICU 74 and
# libxml2.so.2 are missing, and `playwright install --with-deps` does not know the release). So the
# browsers run in Playwright's own image (the one CI's runner matches), started with the host network
# so that the browser reaches Vite on localhost:5173, and the tests connect to it
# (PW_TEST_CONNECT_WS_ENDPOINT).
#   .devcontainer/webkit.sh check      pulls the image, starts WebKit once, stops it (post-create)
#   .devcontainer/webkit.sh [browser]  runs the browser tests in that engine (default: webkit)
# The image tag follows @playwright/test in frontend/package.json: the client and the server of
# Playwright must have the same version.
set -euo pipefail

cd "$(dirname "$0")/.."
version="$(sed -n 's/.*"@playwright\/test": *"\([0-9.]*\)".*/\1/p' frontend/package.json)"
[ -n "$version" ] || { echo "webkit: no @playwright/test version in frontend/package.json" >&2; exit 1; }
image="mcr.microsoft.com/playwright:v$version-noble"
port=3100
name="playwright-server-$port"

command -v docker > /dev/null || { echo "webkit: docker is not available" >&2; exit 1; }
docker info > /dev/null 2>&1 || { echo "webkit: the Docker daemon does not run" >&2; exit 1; }

docker rm -f "$name" > /dev/null 2>&1 || true
trap 'docker rm -f "$name" > /dev/null 2>&1 || true' EXIT

docker pull -q "$image" > /dev/null
docker run -d --rm --init --ipc=host --network host --user pwuser --name "$name" "$image" \
  npx -y "playwright@$version" run-server --host 127.0.0.1 --port "$port" > /dev/null

endpoint="ws://127.0.0.1:$port/"
for _ in $(seq 60); do
  (exec 3<> "/dev/tcp/127.0.0.1/$port") 2> /dev/null && break
  docker ps -q --filter "name=$name" | grep -q . || { docker logs "$name" >&2; echo "webkit: the server stopped" >&2; exit 1; }
  sleep 1
done

if [ "${1:-}" = check ]; then
  cd frontend
  PW_TEST_CONNECT_WS_ENDPOINT="$endpoint" node --input-type=module -e "
    import { webkit } from '@playwright/test';
    const browser = await webkit.connect(process.env.PW_TEST_CONNECT_WS_ENDPOINT);
    console.log('webkit', browser.version());
    await browser.close();"
  exit 0
fi

cd frontend
engine="${1:-webkit}"
shift || true
CROSS_BROWSER="$engine" PW_TEST_CONNECT_WS_ENDPOINT="$endpoint" pnpm run e2e "$@"

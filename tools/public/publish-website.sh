#!/bin/bash
# Copies website/ into the public repo deadrpg75/Sun-Client (releases + website; the code repo is private).
# Its Pages workflow deploys on push: https://deadrpg75.github.io/Sun-Client/
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
W="$(mktemp -d)"; trap 'rm -rf "$W"' EXIT
git clone -q --depth 1 https://github.com/deadrpg75/Sun-Client.git "$W/pub"
rsync -a --delete "$ROOT/website/" "$W/pub/website/"
cd "$W/pub"
git add -A
if git diff --cached --quiet; then echo "Website already up to date"; exit 0; fi
git commit -qm "Website: $(git -C "$ROOT" log -1 --format=%s -- website)"
git push -q origin main
echo "Pushed; Pages deploys in a minute or two"

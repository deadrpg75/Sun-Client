#!/bin/bash
# Copies website/ into the public repo deadrpg75/Sun-Client (releases + website; the code repo is private).
# Its Pages workflow deploys on push: https://deadrpg75.github.io/Sun-Client/
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
W="$(mktemp -d)"; trap 'rm -rf "$W"' EXIT
git clone -q --depth 1 https://github.com/deadrpg75/Sun-Client.git "$W/pub"
rsync -a --delete "$ROOT/website/" "$W/pub/website/"
# stamp local scripts and the stylesheet with the commit, so browsers fetch fresh copies after every publish
# (Pages lets them cache files for 10 minutes). Every reference gets the same stamp, so modules load once.
VER="$(git -C "$ROOT" log -1 --format=%h -- website)"
perl -pi -e "s{(['\"])\./([A-Za-z0-9_-]+\.js)\1}{\$1./\$2?v=$VER\$1}g" "$W/pub/website/js/"*.js
perl -pi -e "s{href=\"style\.css\"}{href=\"style.css?v=$VER\"}; s{src=\"js/main\.js\"}{src=\"js/main.js?v=$VER\"}" "$W/pub/website/index.html"
cd "$W/pub"
git add -A
if git diff --cached --quiet; then echo "Website already up to date"; exit 0; fi
git commit -qm "Website: $(git -C "$ROOT" log -1 --format=%s -- website)"
git push -q origin main
echo "Pushed; Pages deploys in a minute or two"

#!/bin/bash
# Puts the mod files the launcher doesn't carry on the branch "solar-files", where SolarJars downloads them from.
#   usage: publish.sh SunClient-solar-1.21.10-fabric.jar=modern1210/build/libs/sun-client-1.21.10-0.5.0.jar ...
# Every file is stored under its SHA-256, so files that older launchers ask for stay. Commit solar-files.properties
# afterwards: a launcher only accepts the files listed in it.
set -euo pipefail
cd "$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
LIST=launcher/src/main/resources/solar-files.properties
git fetch -q origin solar-files 2>/dev/null && OLD=$(git rev-parse FETCH_HEAD) || OLD=""
TREE=$(mktemp); [ -n "$OLD" ] && git ls-tree "$OLD" > "$TREE"
for a in "$@"; do
  name="${a%%=*}"; file="${a#*=}"; sha=$(shasum -a 256 "$file" | cut -d' ' -f1)
  grep -q "$sha.jar" "$TREE" || printf '100644 blob %s\t%s.jar\n' "$(git hash-object -w "$file")" "$sha" >> "$TREE"
  touch "$LIST"; grep -v "^$name=" "$LIST" > "$LIST.new" || true; echo "$name=$sha" >> "$LIST.new"; mv "$LIST.new" "$LIST"
done
C=$(git commit-tree "$(git mktree < "$TREE")" ${OLD:+-p "$OLD"} -m "Mod files for versions the launcher downloads")
git push origin "$C:refs/heads/solar-files"
rm -f "$TREE"

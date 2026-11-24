#!/bin/bash
# Builds "Vortex Client.app" (launcher + its own Java 17 runtime) from the launcher jar.
#   usage: build-app.sh <launcher jar> <output dir> <version>
set -euo pipefail
JAR="$1"; OUT="$2"; VERSION="$3"
JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 17)}"
WORK="$(dirname "$OUT")/app-work.noindex"
rm -rf "$WORK" "$OUT"; mkdir -p "$WORK/input" "$WORK/Vortex.iconset" "$OUT"
cp "$JAR" "$WORK/input/vortex-launcher.jar"
# macOS bundle versions must start at 1, so 0.3.0 is stored as 1.3.0 (Finder only; the launcher shows the real one)
BUNDLE_VERSION="$VERSION"
[[ "$VERSION" == 0.* ]] && BUNDLE_VERSION="1.${VERSION#0.}"

# icon: render once at 1024px, then let macOS make the .icns
"$JAVA_HOME/bin/java" -jar "$JAR" --write-icon "$WORK/icon.png"
for s in 16 32 128 256 512; do
  sips -z $s $s "$WORK/icon.png" --out "$WORK/Vortex.iconset/icon_${s}x${s}.png" >/dev/null
  sips -z $((s*2)) $((s*2)) "$WORK/icon.png" --out "$WORK/Vortex.iconset/icon_${s}x${s}@2x.png" >/dev/null
done
iconutil -c icns "$WORK/Vortex.iconset" -o "$WORK/Vortex.icns"

"$JAVA_HOME/bin/jpackage" \
  --type app-image \
  --name "Vortex Client" \
  --app-version "$BUNDLE_VERSION" \
  --vendor "Vortex Client" \
  --input "$WORK/input" \
  --main-jar vortex-launcher.jar \
  --main-class com.vortexclient.launcher.Main \
  --icon "$WORK/Vortex.icns" \
  --add-modules java.base,java.desktop,jdk.crypto.ec,jdk.localedata,jdk.zipfs \
  --jlink-options "--strip-debug --no-man-pages --no-header-files" \
  --mac-package-identifier com.vortexclient.launcher \
  --mac-package-name "Vortex Client" \
  --dest "$OUT"
echo "Built $OUT/Vortex Client.app"

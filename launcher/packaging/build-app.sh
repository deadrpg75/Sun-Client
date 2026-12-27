#!/bin/bash
# Builds "Sun Client.app" (launcher + its own Java 17 runtime) from the launcher jar.
#   usage: build-app.sh <launcher jar> <output dir> <version>
set -euo pipefail
JAR="$1"; OUT="$2"; VERSION="$3"
JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 17)}"
WORK="$(dirname "$OUT")/app-work.noindex"
rm -rf "$WORK" "$OUT"; mkdir -p "$WORK/input" "$WORK/Sun.iconset" "$OUT"
cp "$JAR" "$WORK/input/sun-client-launcher.jar"
# macOS bundle versions must start at 1, so 0.3.0 is stored as 1.3.0 (Finder only; the launcher shows the real one)
BUNDLE_VERSION="$VERSION"
[[ "$VERSION" == 0.* ]] && BUNDLE_VERSION="1.${VERSION#0.}"

# icon: render once at 1024px, then let macOS make the .icns
"$JAVA_HOME/bin/java" -jar "$JAR" --write-icon "$WORK/icon.png"
for s in 16 32 128 256 512; do
  sips -z $s $s "$WORK/icon.png" --out "$WORK/Sun.iconset/icon_${s}x${s}.png" >/dev/null
  sips -z $((s*2)) $((s*2)) "$WORK/icon.png" --out "$WORK/Sun.iconset/icon_${s}x${s}@2x.png" >/dev/null
done
iconutil -c icns "$WORK/Sun.iconset" -o "$WORK/Sun.icns"

"$JAVA_HOME/bin/jpackage" \
  --type app-image \
  --name "Sun Client" \
  --app-version "$BUNDLE_VERSION" \
  --vendor "Sun Client" \
  --input "$WORK/input" \
  --main-jar sun-client-launcher.jar \
  --main-class com.sunclient.launcher.Main \
  --icon "$WORK/Sun.icns" \
  --add-modules java.base,java.desktop,jdk.management,jdk.crypto.ec,jdk.localedata,jdk.zipfs \
  --jlink-options "--strip-debug --no-man-pages --no-header-files" \
  --mac-package-identifier com.sunclient.launcher \
  --mac-package-name "Sun Client" \
  --dest "$OUT"
/usr/libexec/PlistBuddy -c "Add :NSAudioCaptureUsageDescription string 'Skybeat moves to the beat of your music. The sound is only measured on this Mac, never saved or sent.'" "$OUT/Sun Client.app/Contents/Info.plist"
# Java's own classes, prepared once: every start skips reading them one by one (3 MB in the download)
"$OUT/Sun Client.app/Contents/runtime/Contents/Home/bin/java" -Xshare:dump >/dev/null 2>&1
codesign --force --deep --preserve-metadata=identifier,entitlements,flags -s - "$OUT/Sun Client.app" 2>/dev/null
# Install into /Applications and leave no second copy behind: macOS registers every .app it sees,
# so a copy in the build folder shows up as a duplicate "Sun Client" in Launchpad and Finder.
LSREG=/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister
APP="${SUN_APP:-/Applications/Sun Client.app}"      # SUN_APP: somewhere else, for tests
rm -rf "$APP"
ditto "$OUT/Sun Client.app" "$APP"
"$LSREG" -u "$OUT/Sun Client.app" >/dev/null 2>&1 || true
rm -rf "$OUT" "$WORK"
"$LSREG" -f "$APP" >/dev/null 2>&1 || true
# the app was called "Vortex Client" before v0.4: retire that copy (to the Trash) so there is only one
OLD="/Applications/Vortex Client.app"
if [ -d "$OLD" ]; then "$LSREG" -u "$OLD" >/dev/null 2>&1 || true; osascript -e "tell application \"Finder\" to delete POSIX file \"$OLD\"" >/dev/null 2>&1 || true; fi
echo "Installed $APP"

#!/bin/bash
# Makes the drag-to-Applications disk image: make-dmg.sh <Sun Client.app> <out.dmg>
# Background drawn by DmgArt.java (Retina via a two-size TIFF); Finder lays the window out through AppleScript.
set -euo pipefail
APP="$1"; OUT="$2"
HERE="$(cd "$(dirname "$0")" && pwd)"
FONTS="$HERE/../../src/main/resources/fonts"
JAVA="${JAVA_HOME:-$(/usr/libexec/java_home -v 17)}/bin/java"
VOL="Sun Client"
WORK="$(mktemp -d)"
trap 'hdiutil detach "/Volumes/$VOL" -quiet -force >/dev/null 2>&1 || true; rm -rf "$WORK"' EXIT

mkdir -p "$WORK/stage/.background" "$WORK/art"
"$JAVA" -Djava.awt.headless=true "$HERE/DmgArt.java" "$FONTS" "$WORK/art"
tiffutil -cathidpicheck "$WORK/art/background.png" "$WORK/art/background@2x.png" -out "$WORK/stage/.background/background.tiff" >/dev/null
ditto "$APP" "$WORK/stage/Sun Client.app"
ln -s /Applications "$WORK/stage/Applications"
# SUN_DMG_LAYOUT=<.DS_Store of an earlier Sun Client image>: reuse its Finder layout (same volume name and
# background path), so no Finder window opens on the screen while building.
if [ -n "$SUN_DMG_LAYOUT" ] && [ -f "$SUN_DMG_LAYOUT" ]; then cp "$SUN_DMG_LAYOUT" "$WORK/stage/.DS_Store"; fi

hdiutil detach "/Volumes/$VOL" -quiet -force >/dev/null 2>&1 || true
hdiutil create -quiet -srcfolder "$WORK/stage" -volname "$VOL" -fs HFS+ -format UDRW -ov "$WORK/rw.dmg"
hdiutil attach -quiet -readwrite -noverify -noautoopen ${SUN_DMG_LAYOUT:+-nobrowse} "$WORK/rw.dmg"

if [ -z "$SUN_DMG_LAYOUT" ]; then
osascript <<EOF
tell application "Finder"
  tell disk "$VOL"
    open
    set current view of container window to icon view
    set toolbar visible of container window to false
    set statusbar visible of container window to false
    set bounds of container window to {200, 120, 840, 568}
    set o to the icon view options of container window
    set arrangement of o to not arranged
    set icon size of o to 128
    set text size of o to 12
    set background picture of o to file ".background:background.tiff"
    set position of item "Sun Client.app" of container window to {160, 190}
    set position of item "Applications" of container window to {480, 190}
    close
    open
    set toolbar visible of container window to false
    set statusbar visible of container window to false
    set bounds of container window to {200, 120, 840, 568}
    update without registering applications
    delay 2
    close
  end tell
end tell
EOF
fi
chflags hidden "/Volumes/$VOL/.background" 2>/dev/null || true
sync
hdiutil detach "/Volumes/$VOL" -quiet
rm -f "$OUT"
hdiutil convert -quiet "$WORK/rw.dmg" -format UDZO -imagekey zlib-level=9 -o "$OUT"
echo "Made $OUT"

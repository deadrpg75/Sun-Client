#!/bin/bash
# Builds Sun Client's two Windows DLLs from source into the resources of the launcher and the mods:
#   sunvideo.dll (Home video, launcher/src/native/sunvideo_win.c), sunwin.dll (recording, fullscreen and display
#   scaling, mod/src/native/sunwin.c). Run it before Gradle; the GitHub build always does, so releases never contain
#   a DLL that was made on another computer.
# Needs: mingw-w64, curl, unzip, python3.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$HERE/../../.."
CC="${MINGW_PREFIX:-x86_64-w64-mingw32}-gcc"
command -v "$CC" >/dev/null || { echo "Needs mingw-w64 ($CC). macOS: brew install mingw-w64, Ubuntu: apt install mingw-w64"; exit 1; }
. "$HERE/windows-jdk.sh"
JNI=(-I"$WINJDK/include" -I"$WINJDK/include/win32")
# no build time in the file: the same source and compiler give the same DLL
LINK=(-static-libgcc -Wl,--kill-at -Wl,--no-insert-timestamp)

"$CC" -shared -O2 -s "${JNI[@]}" "$ROOT/launcher/src/native/sunvideo_win.c" \
  -o "$ROOT/launcher/src/main/resources/natives/sunvideo.dll" \
  -lmfplat -lmfreadwrite -lmfuuid -lole32 -lpropsys "${LINK[@]}"

"$CC" -shared -O2 -s -Wall "${JNI[@]}" "$ROOT/mod/src/native/sunwin.c" \
  -o "$ROOT/mod/src/main/resources/natives/sunwin.dll" \
  -lmfplat -lmfreadwrite -lmfuuid -lole32 -lgdi32 "${LINK[@]}"
for m in modern modern26; do
  cp "$ROOT/mod/src/main/resources/natives/sunwin.dll" "$ROOT/$m/src/main/resources/natives/sunwin.dll"
done
echo "Built sunvideo.dll and sunwin.dll"

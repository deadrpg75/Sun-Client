#!/bin/bash
# Builds the launcher's native helpers (universal arm64 + x86_64) into the launcher's resources:
# notifications (sunnotify), the Home background video decoder (sunvideo) and the app menu's Check for Updates (sunmenu).
set -e
cd "$(dirname "$0")"
J=$(/usr/libexec/java_home -v 17)
clang -arch arm64 -arch x86_64 -mmacosx-version-min=11.0 -dynamiclib -fno-objc-arc -O2 \
  -I"$J/include" -I"$J/include/darwin" sunnotify.m -framework Foundation -framework UserNotifications \
  -o ../main/resources/natives/libsunnotify.dylib
strip -S -x ../main/resources/natives/libsunnotify.dylib
clang -arch arm64 -arch x86_64 -mmacosx-version-min=11.0 -dynamiclib -fno-objc-arc -O2 -Wno-deprecated-declarations \
  -I"$J/include" -I"$J/include/darwin" sunvideo.m -framework Foundation -framework AVFoundation -framework CoreMedia -framework CoreVideo \
  -o ../main/resources/natives/libsunvideo.dylib
strip -S -x ../main/resources/natives/libsunvideo.dylib
clang -arch arm64 -arch x86_64 -mmacosx-version-min=11.0 -dynamiclib -fno-objc-arc -O2 \
  -I"$J/include" -I"$J/include/darwin" sunmenu.m -framework Cocoa \
  -o ../main/resources/natives/libsunmenu.dylib
strip -S -x ../main/resources/natives/libsunmenu.dylib
# Windows video decoder (Media Foundation), cross-compiled with mingw-w64 against the Windows JDK's JNI headers
# (packaging/windows/build.sh caches that JDK in ~/.cache/sun-client-build).
WJ=$(ls -d "$HOME"/.cache/sun-client-build/OpenJDK*_x64_windows_* 2>/dev/null | grep -v '\.zip$' | head -1)
if [ -n "$WJ" ] && command -v x86_64-w64-mingw32-gcc >/dev/null; then
  x86_64-w64-mingw32-gcc -shared -O2 -s -I"$WJ/include" -I"$WJ/include/win32" sunvideo_win.c \
    -o ../main/resources/natives/sunvideo.dll -lmfplat -lmfreadwrite -lmfuuid -lole32 -lpropsys -static-libgcc -Wl,--kill-at
else
  echo "skipped sunvideo.dll (needs mingw-w64 and the cached Windows JDK)"
fi

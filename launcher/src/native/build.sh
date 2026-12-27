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
# The Windows decoder (sunvideo.dll) is built by packaging/windows/natives.sh.

#!/bin/bash
# Builds the universal (arm64 + x86_64) helper into the mod's resources.
set -e
cd "$(dirname "$0")"
J=/Library/Java/JavaVirtualMachines/zulu-8.jdk/Contents/Home; [ -f "$J/include/jni.h" ] || J=$(/usr/libexec/java_home -v 17)
clang -arch arm64 -arch x86_64 -mmacosx-version-min=10.13 -dynamiclib -fno-objc-arc -O2 -Wl,-rpath,/usr/lib/swift \
  -I"$J/include" -I"$J/include/darwin" sunmac.m -framework Cocoa -framework OpenGL -framework QuartzCore -framework AVFoundation -framework CoreMedia -framework CoreVideo -framework CoreAudio -o ../main/resources/natives/libsunmac.dylib
strip -S -x ../main/resources/natives/libsunmac.dylib

# Windows helper (DPI awareness + Afterglow via Media Foundation), cross-compiled with mingw-w64 against the
# Windows JDK's JNI headers (packaging/windows/build.sh caches that JDK in ~/.cache/sun-client-build).
WJ=$(ls -d "$HOME"/.cache/sun-client-build/OpenJDK*_x64_windows_* 2>/dev/null | grep -v '\.zip$' | head -1)
if [ -n "$WJ" ] && command -v x86_64-w64-mingw32-gcc >/dev/null; then
  x86_64-w64-mingw32-gcc -shared -O2 -s -Wall -I"$WJ/include" -I"$WJ/include/win32" sunwin.c \
    -o ../main/resources/natives/sunwin.dll -lmfplat -lmfreadwrite -lmfuuid -lole32 -lgdi32 -static-libgcc -Wl,--kill-at
else
  echo "skipped sunwin.dll (needs mingw-w64 and the cached Windows JDK)"
fi

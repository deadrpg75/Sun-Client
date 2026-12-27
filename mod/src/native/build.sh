#!/bin/bash
# Builds the universal (arm64 + x86_64) helper into the mod's resources.
set -e
cd "$(dirname "$0")"
J=/Library/Java/JavaVirtualMachines/zulu-8.jdk/Contents/Home; [ -f "$J/include/jni.h" ] || J=$(/usr/libexec/java_home -v 17)
clang -arch arm64 -arch x86_64 -mmacosx-version-min=10.13 -dynamiclib -fno-objc-arc -O2 -Wl,-rpath,/usr/lib/swift \
  -I"$J/include" -I"$J/include/darwin" sunmac.m -framework Cocoa -framework OpenGL -framework QuartzCore -framework AVFoundation -framework CoreMedia -framework CoreVideo -framework CoreAudio -o ../main/resources/natives/libsunmac.dylib
strip -S -x ../main/resources/natives/libsunmac.dylib

# The Windows helper (sunwin.dll) is built by launcher/packaging/windows/natives.sh.

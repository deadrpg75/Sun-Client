#!/bin/bash
# Builds the launcher's notification helper (universal arm64 + x86_64) into the launcher's resources.
set -e
cd "$(dirname "$0")"
J=$(/usr/libexec/java_home -v 17)
clang -arch arm64 -arch x86_64 -mmacosx-version-min=11.0 -dynamiclib -fno-objc-arc -O2 \
  -I"$J/include" -I"$J/include/darwin" sunnotify.m -framework Foundation -framework UserNotifications \
  -o ../main/resources/natives/libsunnotify.dylib
strip -S -x ../main/resources/natives/libsunnotify.dylib

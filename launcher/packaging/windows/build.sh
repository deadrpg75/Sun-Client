#!/bin/bash
# Builds the Windows (x64) Sun Client from macOS or Linux:
#   <out>/Sun Client/            Sun Client.exe, app/sun-client-launcher.jar, runtime/ (jlinked Java 21 for Windows)
#   <out>/SunClient-<ver>-windows-x64.zip   the same folder, portable
# The installer (SunClientSetup-<ver>.exe) is made from that folder by sunclient.iss with Inno Setup on Windows
# (see .github/workflows/windows.yml).
#
# Usage: build.sh <sun-client-launcher.jar> <out dir> <version>
# Needs: mingw-w64 (x86_64-w64-mingw32-gcc / -windres), curl, unzip, a JDK for running the launcher jar.
# Downloads (once, into ~/.cache/sun-client-build): Temurin 21 JDK for Windows x64, and if no local JDK has the exact
# same version, the matching Temurin 21 JDK for this machine (jlink must be the same build as the jmods).
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
JAR="$1"; OUT="$2"; VER="$3"
CACHE="${SUN_BUILD_CACHE:-$HOME/.cache/sun-client-build}"
mkdir -p "$CACHE" "$OUT"
CC="${MINGW_PREFIX:-x86_64-w64-mingw32}-gcc"
WINDRES="${MINGW_PREFIX:-x86_64-w64-mingw32}-windres"
command -v "$CC" >/dev/null || { echo "Needs mingw-w64 ($CC). macOS: brew install mingw-w64, Ubuntu: apt install mingw-w64"; exit 1; }

adoptium() { # <url> <file>: download with Adoptium's checksum
  local url="$1" file="$2"
  [ -s "$file" ] && return 0
  echo "Downloading $(basename "$file")…"
  curl -fL --retry 3 -o "$file.part" "$url"
  mv "$file.part" "$file"
}

# 1. Windows JDK 21 (jmods for jlink, jni.h for the exe)
WINZIP="$(ls "$CACHE"/OpenJDK21U-jdk_x64_windows_hotspot_*.zip 2>/dev/null | sort | tail -1 || true)"
if [ -z "$WINZIP" ]; then
  INFO="$(curl -fsSL 'https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse')"
  NAME="$(printf '%s' "$INFO" | python3 -c 'import json,sys; print(json.load(sys.stdin)[0]["binary"]["package"]["name"])')"
  LINK="$(printf '%s' "$INFO" | python3 -c 'import json,sys; print(json.load(sys.stdin)[0]["binary"]["package"]["link"])')"
  SUM="$(printf '%s' "$INFO" | python3 -c 'import json,sys; print(json.load(sys.stdin)[0]["binary"]["package"]["checksum"])')"
  WINZIP="$CACHE/$NAME"
  adoptium "$LINK" "$WINZIP"
  echo "$SUM  $WINZIP" | shasum -a 256 -c - >/dev/null || { rm -f "$WINZIP"; echo "Checksum mismatch for $NAME"; exit 1; }
fi
WINJDK="$CACHE/$(basename "$WINZIP" .zip)"
if [ ! -d "$WINJDK" ]; then
  rm -rf "$WINJDK.tmp"; mkdir -p "$WINJDK.tmp"
  unzip -q "$WINZIP" -d "$WINJDK.tmp"
  mv "$WINJDK.tmp"/* "$WINJDK" && rmdir "$WINJDK.tmp"
fi
WINVER="$(tr -d '\r' < "$WINJDK/release" | sed -n 's/^JAVA_RUNTIME_VERSION="\(.*\)"/\1/p')"     # e.g. 21.0.13.1+2-LTS
RELNAME="jdk-${WINVER%-LTS}"                                                       # jdk-21.0.13.1+2

# 2. a jlink of exactly that version for this machine
JLINK=""
for home in ${JLINK_JDK:-} /Library/Java/JavaVirtualMachines/*/Contents/Home "$HOME"/Library/Java/JavaVirtualMachines/*/Contents/Home \
            /usr/lib/jvm/* "$CACHE"/host-*/*/Contents/Home "$CACHE"/host-*/*; do
  [ -x "$home/bin/jlink" ] && [ -f "$home/release" ] || continue
  if grep -q "JAVA_RUNTIME_VERSION=\"$WINVER\"" "$home/release"; then JLINK="$home/bin/jlink"; break; fi
done
if [ -z "$JLINK" ]; then
  case "$(uname -s)-$(uname -m)" in
    Darwin-arm64) HOS=mac; HARCH=aarch64;; Darwin-x86_64) HOS=mac; HARCH=x64;;
    Linux-aarch64) HOS=linux; HARCH=aarch64;; *) HOS=linux; HARCH=x64;;
  esac
  HOST="$CACHE/host-$RELNAME-$HOS-$HARCH"
  if [ ! -d "$HOST" ]; then
    ENC="$(python3 -c 'import sys,urllib.parse; print(urllib.parse.quote(sys.argv[1]))' "$RELNAME")"
    adoptium "https://api.adoptium.net/v3/binary/version/$ENC/$HOS/$HARCH/jdk/hotspot/normal/eclipse" "$HOST.tar.gz"
    mkdir -p "$HOST" && tar -xzf "$HOST.tar.gz" -C "$HOST" && rm -f "$HOST.tar.gz"
  fi
  JLINK="$(ls -d "$HOST"/*/Contents/Home/bin/jlink "$HOST"/*/bin/jlink 2>/dev/null | head -1)"
fi
echo "jlink: $JLINK ($WINVER)"

# 3. stage
STAGE="$OUT/Sun Client"
rm -rf "$STAGE"; mkdir -p "$STAGE/app"
cp "$JAR" "$STAGE/app/sun-client-launcher.jar"
# jdeps: the launcher only needs java.base + java.desktop (Swing). jdk.crypto.ec = TLS with EC keys (Mojang, Modrinth),
# jdk.crypto.mscapi = Windows certificate store, jdk.charsets = legacy code pages, jdk.accessibility = screen readers
"$JLINK" --module-path "$WINJDK/jmods" \
  --add-modules java.base,java.desktop,jdk.management,jdk.crypto.ec,jdk.crypto.mscapi,jdk.charsets,jdk.accessibility \
  --strip-debug --no-header-files --no-man-pages --compress=zip-6 \
  --output "$STAGE/runtime"

# 4. Sun Client.exe
BUILD="$OUT/exe-build"; rm -rf "$BUILD"; mkdir -p "$BUILD"
JAVA_RUN="${JAVA_RUN:-java}"
"$JAVA_RUN" -Djava.awt.headless=true -jar "$JAR" --write-ico "$BUILD/sunclient.ico"
cp "$HERE/launcher.rc" "$HERE/launcher.manifest" "$BUILD/"
IFS=. read -r MAJ MIN PAT _REST <<< "${VER}.0.0"
"$WINDRES" -I"$BUILD" -DVER_MAJOR="$MAJ" -DVER_MINOR="$MIN" -DVER_PATCH="${PAT:-0}" -DVER_STRING="\\\"$VER\\\"" \
  "$BUILD/launcher.rc" -O coff -o "$BUILD/launcher.res.o"
"$CC" -O2 -s -municode -mwindows -Wall -Wno-unused-parameter \
  -I"$WINJDK/include" -I"$WINJDK/include/win32" \
  "$HERE/launcher.c" "$BUILD/launcher.res.o" -lshell32 -lole32 -luuid -Wl,--stack,8388608 -o "$STAGE/Sun Client.exe"
cp "$BUILD/sunclient.ico" "$OUT/sunclient.ico"
rm -rf "$BUILD"

# 5. portable zip
ZIP="$OUT/SunClient-$VER-windows-x64.zip"
rm -f "$ZIP"
(cd "$OUT" && zip -qr -9 "$(basename "$ZIP")" "Sun Client")
echo "Built $STAGE"
echo "      $ZIP ($(du -h "$ZIP" | cut -f1))"

#!/bin/bash
# Sourced by build.sh and natives.sh: finds or downloads (once, checksum verified) the Temurin 21 JDK for Windows x64
# and sets CACHE and WINJDK. It brings the jmods for jlink and the JNI headers for the exe and the DLLs.
CACHE="${SUN_BUILD_CACHE:-$HOME/.cache/sun-client-build}"
mkdir -p "$CACHE"

adoptium() { # <url> <file>: download with Adoptium's checksum
  local url="$1" file="$2"
  [ -s "$file" ] && return 0
  echo "Downloading $(basename "$file")…"
  curl -fL --retry 3 -o "$file.part" "$url"
  mv "$file.part" "$file"
}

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

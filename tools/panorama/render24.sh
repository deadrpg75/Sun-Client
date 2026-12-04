#!/bin/bash
# Renders the 24 s wallpaper loop on every core (resuming any frames already there), shows live progress, then
# encodes wallpapers/cliff_sunset_loop_24s.mp4.   bash render24.sh <frames dir>
FRAMES=${1:?frames dir}
TOTAL=720
HERE=$(cd "$(dirname "$0")" && pwd)
OUT="$HERE/../../../wallpapers/cliff_sunset_loop_24s.mp4"
JAR="$HOME/Library/Application Support/SunClient/versions/1.8.9/1.8.9.jar"
JAVA=$(/usr/libexec/java_home -v 17)/bin/java
mkdir -p "$FRAMES"
LOG="$FRAMES/../render24.log"

"$JAVA" -Xmx6g -Dthreads=$(sysctl -n hw.ncpu) -Dloop=24 -Danim "$HERE/CliffSunset.java" "$JAR" "$FRAMES" 1920 1080 2 > "$LOG" 2>&1 &
PID=$!
trap 'kill $PID 2>/dev/null; echo; echo "stopped"; exit 1' INT TERM

START=$(date +%s)
FIRST=$(ls "$FRAMES" | grep -c '\.jpg$')
while kill -0 $PID 2>/dev/null; do
  N=$(ls "$FRAMES" | grep -c '\.jpg$')
  NOW=$(date +%s); EL=$((NOW - START)); DONE=$((N - FIRST))
  if [ $DONE -gt 0 ]; then ETA=$(( (TOTAL - N) * EL / DONE )); ETAS=$(printf '%dm%02ds left' $((ETA / 60)) $((ETA % 60))); else ETAS="starting..."; fi
  PCT=$((N * 100 / TOTAL)); BAR=$(printf '%*s' $((PCT / 2)) '' | tr ' ' '#')
  printf '\r  frames %3d / %d  [%-50s] %3d%%  %s   ' "$N" "$TOTAL" "$BAR" "$PCT" "$ETAS"
  sleep 1
done
wait $PID || { echo; echo "render failed, see $LOG"; tail -5 "$LOG"; exit 1; }
echo; echo "  rendered all frames in $(( ($(date +%s) - START) / 60 )) min, encoding..."
swift "$HERE/encode.swift" "$FRAMES" "$OUT" 30 16 && echo "  done: $OUT"

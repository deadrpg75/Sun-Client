#!/bin/bash
# Unattended 1.21.11 test: builds the launcher (with the Fabric mod), starts an instance with Sun Client's AutoTest
# (screenshots + FPS bench), then restores the instance's Dynamic FPS config.
#   tools/test-modern/run.sh [instance-id] [extra JVM -D options...]
# Dynamic FPS limits an unfocused window to a few FPS, and a test window started from a script is never focused,
# so it's paused for the run (focused play behaves the same: Dynamic FPS does nothing while you play).
set -u
cd "$(dirname "$0")/../.."
ID="${1:-max-fps-1-21-11}"; shift || true
DATA="$HOME/Library/Application Support/SunClient/instances/$ID"
LOG="${TEST_LOG:-/tmp/sunclient-test.log}"
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
if [ -z "${NO_BUILD:-}" ]; then ./gradlew :launcher:jar -q -x syncDefaultInstance || exit 1; fi
DF="$DATA/config/dynamic_fps.json"
# never back up the paused stub itself (an interrupted run used to leave it behind for good)
[ -f "$DF" ] && ! grep -q "^{\"enabled\": false}$" "$DF" && cp "$DF" "$DF.testbak"
mkdir -p "$DATA/config"; echo '{"enabled": false}' > "$DF"
rm -f "$DATA"/screenshots/sunclient-*.png "$DATA/sunclient-bench.txt"
JAVA_TOOL_OPTIONS="-Dsunclient.autotest=true $*" "$JAVA_HOME/bin/java" -Dsun.devOffline=true -jar "launcher/build/libs/sun-client-launcher-$(sed -n 's/^version = "\(.*\)"/\1/p' launcher/build.gradle.kts).jar" --nogui --instance "$ID" > "$LOG" 2>&1
CODE=$?
if [ -f "$DF.testbak" ]; then mv "$DF.testbak" "$DF"; else rm -f "$DF"; fi
echo "exit $CODE"; cat "$DATA/sunclient-bench.txt" 2>/dev/null
grep -E "Game crashed|Exception|ERROR" "$LOG" | grep -vE "Realms|401|authlib|SignedJWT|profile key|user properties|feature flags|jei|BlockOcclusionCache|Caused by: com.mojang.authlib" | head -20

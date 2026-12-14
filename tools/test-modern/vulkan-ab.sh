#!/bin/bash
# Vulkan vs OpenGL on 26.3: runs the FPS bench (forward / ground / sky) with each graphics backend, alternating
# order every round. The backend is read at launch, so every bench is a fresh game start. Medians per backend go to
# the end of the output, and the full rows go to <instance>/vulkan-ab.txt. options.txt is restored afterwards.
#   tools/test-modern/vulkan-ab.sh [instance-id] [rounds]
# Keep the screen awake and the window in front while it runs: an unfocused window is throttled to a few FPS.
set -u
cd "$(dirname "$0")/../.."
ID="${1:-max-fps-26-3}"; ROUNDS="${2:-3}"
DATA="$HOME/Library/Application Support/SunClient/instances/$ID"
OPT="$DATA/options.txt"
RESULTS="$DATA/vulkan-ab.txt"
LOG="${TEST_LOG:-$DATA/vulkan-ab-game.log}"
[ -f "$OPT" ] || { echo "no options.txt in $DATA (start the instance once first)"; exit 1; }
cp "$OPT" "$OPT.abbak"
restore() { mv "$OPT.abbak" "$OPT"; }
trap restore EXIT
: > "$RESULTS"

set_backend() {
  python3 - "$OPT" "$1" <<'PY'
import sys
path, backend = sys.argv[1], sys.argv[2]
lines = open(path, encoding="utf8").read().splitlines()
out, done = [], False
for l in lines:
    if l.startswith("preferredGraphicsBackend:"):
        out.append('preferredGraphicsBackend:"%s"' % backend); done = True
    else:
        out.append(l)
if not done:
    out.append('preferredGraphicsBackend:"%s"' % backend)
open(path, "w", encoding="utf8").write("\n".join(out) + "\n")
PY
}

for r in $(seq 1 "$ROUNDS"); do
  if [ $((r % 2)) -eq 1 ]; then ORDER="vulkan opengl"; else ORDER="opengl vulkan"; fi
  for b in $ORDER; do
    set_backend "$b"
    echo "round $r: $b"
    if [ "$r" -eq 1 ] && [ "$b" = "$(echo $ORDER | cut -d' ' -f1)" ]; then BUILD=""; else BUILD=1; fi
    OUTPUT=$(NO_BUILD=${BUILD:-} TEST_LOG="$LOG" ./tools/test-modern/run.sh "$ID" 2>&1)
    echo "$OUTPUT" | grep -E "FPS|exit" | sed "s/^/  /"
    # which backend the game actually reported (the log line format differs by build, so keep what matches)
    ACTUAL=$(grep -ioE "vulkan|opengl" "$LOG" 2>/dev/null | sort | uniq -c | tr -s ' ' | tr '\n' ' ')
    F=$(echo "$OUTPUT" | sed -n 's/^forward: \([0-9]*\) FPS.*/\1/p')
    G=$(echo "$OUTPUT" | sed -n 's/^ground: \([0-9]*\) FPS.*/\1/p')
    S=$(echo "$OUTPUT" | sed -n 's/^sky: \([0-9]*\) FPS.*/\1/p')
    echo "$r $b forward=$F ground=$G sky=$S log:[$ACTUAL]" >> "$RESULTS"
  done
done

python3 - "$RESULTS" <<'PY'
import sys, re, statistics
rows = {}
for line in open(sys.argv[1], encoding="utf8"):
    m = re.match(r"(\d+) (\w+) forward=(\d*) ground=(\d*) sky=(\d*)", line)
    if not m: continue
    b = m.group(2)
    for k, v in zip(("forward", "ground", "sky"), m.group(3, 4, 5)):
        if v: rows.setdefault(b, {}).setdefault(k, []).append(int(v))
print("\nmedian FPS over rounds (raw rows in %s)" % sys.argv[1])
for b in ("vulkan", "opengl"):
    if b not in rows: continue
    med = {k: statistics.median(v) for k, v in rows[b].items()}
    print("  %-7s forward %5s  ground %5s  sky %5s" % (b, med.get("forward", "-"), med.get("ground", "-"), med.get("sky", "-")))
PY

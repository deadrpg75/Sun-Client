#!/bin/bash
# Builds LWJGL 2 for Apple Silicon (arm64) from LWJGL's own source, for Sun's native mode.
# Output goes to launcher/src/main/resources/arm64/ (liblwjgl.dylib, openal.dylib, lwjgl.jar, lwjgl_util.jar).
#
# Needs: Xcode command line tools (clang), an arm64 Java 8 JDK (e.g. Azul Zulu 8), git, curl.
#   tools/lwjgl-arm64/build.sh [work dir]
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/../.." && pwd)"
WORK="${1:-$HOME/lwjgl-arm64-build}"
OUT="$REPO/launcher/src/main/resources/arm64"
JDK=/Library/Java/JavaVirtualMachines/zulu-8.jdk/Contents/Home
ANT_V=1.10.15
mkdir -p "$WORK" && cd "$WORK"

# 1. LWJGL 2 source (last 2.9.4 commit) and Apache Ant, checksum-verified
[ -d lwjgl ] || git clone --depth 1 https://github.com/LWJGL/lwjgl.git
if [ ! -d "apache-ant-$ANT_V" ]; then
  curl -sfLO "https://archive.apache.org/dist/ant/binaries/apache-ant-$ANT_V-bin.zip"
  curl -sfL "https://archive.apache.org/dist/ant/binaries/apache-ant-$ANT_V-bin.zip.sha512" -o ant.sha512
  [ "$(cut -c1-128 ant.sha512)" = "$(shasum -a 512 apache-ant-$ANT_V-bin.zip | cut -c1-128)" ] || { echo "Ant checksum mismatch"; exit 1; }
  unzip -q "apache-ant-$ANT_V-bin.zip"
fi
export JAVA_HOME="$JDK" PATH="$WORK/apache-ant-$ANT_V/bin:$JDK/bin:$PATH"

# 2. Generate the GL/AL bindings, compile the Java side, write JNI headers
cd lwjgl
ant generate-all compile headers
# One fix for current SDKs: pass BOOL directly to setWantsBestResolutionOpenGLSurface (Retina)
sed -i '' 's/\[window_info->view performSelector:NSSelectorFromString(@"setWantsBestResolutionOpenGLSurface:") withObject:YES\];/[window_info->view setWantsBestResolutionOpenGLSurface:YES];/' src/native/macosx/org_lwjgl_opengl_Display.m

# Run NSOpenGLContext view calls on the main thread (current macOS aborts otherwise)
python3 "$HERE/patch_mainthread.py" "$WORK/lwjgl"
# Only refresh the GL context when the window size / scale changes (it ran every frame)
python3 "$HERE/patch_update.py" "$WORK/lwjgl"
# Mouse buttons 4 and 5 (they all arrived as the middle button)
python3 "$HERE/patch_mousebuttons.py" "$WORK/lwjgl"
# Test runs: SUN_HIDDEN_WINDOW=1 creates the window invisible, at the back, without focus
python3 "$HERE/patch_hidden.py" "$WORK/lwjgl"
# The Java patches above only take effect after a recompile (the first compile ran before them)
ant compile

# 3. Compile the natives for arm64 (jawt_md.h restores a struct from Apple's removed JavaVM.framework)
mkdir -p "$WORK/compat/JavaVM" "$WORK/obj"
cp "$HERE/jawt_md.h" "$WORK/compat/jawt_md.h"
printf '#include "../jawt_md.h"\n' > "$WORK/compat/JavaVM/jawt_md.h"
N=src/native
for f in $N/macosx/*.m $N/macosx/*.c $N/common/*.c $N/common/opengl/*.c $N/generated/openal/*.c $N/generated/opencl/*.c $N/generated/opengl/*.c; do
  [ -f "$f" ] || continue
  clang -arch arm64 -mmacosx-version-min=11.0 -ObjC -O2 -w -c -fPIC '-DCGDisplayBitsPerPixel(d)=32' \
    -I"$WORK/compat" -I"$JDK/include" -I"$JDK/include/darwin" -I$N/common -I$N/common/opengl -I$N/macosx \
    "$f" -o "$WORK/obj/$(echo "$f" | tr '/' '_').o"
done
mkdir -p "$OUT"
clang -arch arm64 -mmacosx-version-min=11.0 -dynamiclib -o "$OUT/liblwjgl.dylib" "$WORK"/obj/*.o \
  -framework Foundation -framework AppKit -framework Carbon -framework OpenGL -framework QuartzCore \
  -framework CoreFoundation -framework ApplicationServices -Wl,-undefined,dynamic_lookup
strip -S -x "$OUT/liblwjgl.dylib"

# 4. openal.dylib: forwards to macOS's built-in OpenAL
echo 'void sun_openal_shim(void) {}' > "$WORK/openal_shim.c"
clang -arch arm64 -mmacosx-version-min=11.0 -dynamiclib -o "$OUT/openal.dylib" "$WORK/openal_shim.c" -framework OpenAL -Wl,-reexport_framework,OpenAL

# 5. Java jars matching the natives (same class set as Mojang's 2.9.x jars)
cd bin
{ find org/lwjgl -name "*.class" | grep -vE "^org/lwjgl/(util|test|examples|opengles)/"; ls org/lwjgl/opengles/ContextAttribs*.class; } > "$WORK/lwjgl.list"
find org/lwjgl/util -name "*.class" > "$WORK/util.list"
jar cf "$OUT/lwjgl.jar" @"$WORK/lwjgl.list"
jar cf "$OUT/lwjgl_util.jar" @"$WORK/util.list"
echo "Done: $OUT"

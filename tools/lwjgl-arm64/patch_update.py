"""Stops LWJGL's macOS Display.update() from refreshing the GL context on every frame.

LWJGL 2's MacOSXDisplay.update() hard-codes should_update = true: each frame it reads GL_VIEWPORT back (a GPU
sync) and calls NSOpenGLContext update, which patch_mainthread.py runs on the main thread (a round trip).
That showed up as ~12% of frame time at high FPS. The context only needs updating when the window's size or
pixel scale changes, so update then, plus once a second as a safety net.
Usage: patch_update.py <lwjgl checkout>
"""
import sys
p = sys.argv[1] + "/src/java/org/lwjgl/opengl/MacOSXDisplay.java"
s = open(p).read()
old = """	public void update() {
		boolean should_update = true;
"""
new = """	private int sun_w = -1, sun_h = -1;
	private float sun_s = -1;
	private long sun_t;

	public void update() {
		int vw = getWidth(), vh = getHeight();
		float vs = getPixelScaleFactor();
		long vt = System.nanoTime();
		boolean should_update = vw != sun_w || vh != sun_h || vs != sun_s || vt - sun_t > 1000000000L;
		if (should_update) { sun_w = vw; sun_h = vh; sun_s = vs; sun_t = vt; }
"""
if "sun_w" in s:
    print("already patched")
else:
    assert old in s, "MacOSXDisplay.update() not found"
    open(p, "w").write(s.replace(old, new))
    print("patched", p)

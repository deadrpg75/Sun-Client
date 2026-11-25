"""Mouse buttons 4 and 5 (side buttons) on macOS.

LWJGL 2's Cocoa view reports every "other" mouse button as button 2 (middle), and MacOSXNativeMouse only has
room for 3 buttons, so side buttons all arrived as the middle button ("Button 3" in Minecraft). Report the real
button number and make room for 8 buttons.  Usage: patch_mousebuttons.py <lwjgl checkout>
"""
import sys
root = sys.argv[1]

def patch(rel, pairs):
    p = root + "/" + rel
    s = open(p).read()
    for old, new in pairs:
        if new in s:
            continue
        assert old in s, (rel, old)
        s = s.replace(old, new)
    open(p, "w").write(s)
    print("patched", rel)

patch("src/native/macosx/org_lwjgl_opengl_Display.m", [
    ("- (void)otherMouseDown:(NSEvent *)event {\n\t[self mouseButtonState:event :2 :1];",
     "- (void)otherMouseDown:(NSEvent *)event {\n\tint b = (int)[event buttonNumber];\n\t[self mouseButtonState:event :(b >= 2 && b < 8 ? b : 2) :1];"),
    ("- (void)otherMouseUp:(NSEvent *)event {\n\t[self mouseButtonState:event :2 :0];",
     "- (void)otherMouseUp:(NSEvent *)event {\n\tint b = (int)[event buttonNumber];\n\t[self mouseButtonState:event :(b >= 2 && b < 8 ? b : 2) :0];"),
])
patch("src/java/org/lwjgl/opengl/MacOSXNativeMouse.java", [
    ("private static final int NUM_BUTTONS = 3;", "private static final int NUM_BUTTONS = 8;   // was 3: side buttons (4, 5) had no slot"),
])
patch("src/java/org/lwjgl/opengl/MacOSXDisplay.java", [
    ("\tpublic int getButtonCount() {\n\t\treturn AWTUtil.getButtonCount();",
     "\tpublic int getButtonCount() {\n\t\treturn 8;   // native mouse: left, right, middle, side buttons (was AWT's 3)"),
])

"""Lets test runs create the game window without it ever showing up on the user's screen.

With the environment variable SUN_HIDDEN_WINDOW set, LWJGL's macOS window is created fully transparent, ignores
the mouse, stays out of the window cycle and is ordered to the very back instead of makeKeyAndOrderFront, so it
never takes focus or covers anything. The GL context renders as usual (screenshots come from Minecraft's
framebuffer). Use it together with -Dapple.awt.UIElement=true so the Java process gets no Dock icon and never
activates. Without the variable nothing changes.
Usage: patch_hidden.py <lwjgl checkout>
"""
import sys
p = sys.argv[1] + "/src/native/macosx/org_lwjgl_opengl_Display.m"
s = open(p).read()
old = "\t[window_info->window makeKeyAndOrderFront:[NSApplication sharedApplication]];\n}"
new = """\tif (getenv("SUN_HIDDEN_WINDOW") != NULL) {
\t\t[window_info->window setAlphaValue:0.0];
\t\t[window_info->window setIgnoresMouseEvents:YES];
\t\t[window_info->window setCollectionBehavior:[window_info->window collectionBehavior] | NSWindowCollectionBehaviorTransient | NSWindowCollectionBehaviorIgnoresCycle];
\t\t[window_info->window orderBack:nil];
\t} else {
\t\t[window_info->window makeKeyAndOrderFront:[NSApplication sharedApplication]];
\t}
}"""
if "SUN_HIDDEN_WINDOW" in s:
    print("already patched")
else:
    assert old in s, "makeKeyAndOrderFront call not found"
    if "#include <stdlib.h>" not in s:
        s = "#include <stdlib.h>\n" + s
    open(p, "w").write(s.replace(old, new, 1))
    print("patched", p)

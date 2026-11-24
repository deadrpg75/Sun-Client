#!/usr/bin/env python3
"""Runs NSOpenGLContext setView/update/clearDrawable on the main thread.

Current macOS aborts the process when these are called from any other thread
("-[NSOpenGLContext setView:] must be called from the main thread"), and LWJGL 2 calls them from the
game thread. The Java launcher keeps a run loop on the main thread, so dispatch_sync is safe.
Usage: patch_mainthread.py <lwjgl source dir>
"""
import sys

path = sys.argv[1] + "/src/native/macosx/org_lwjgl_opengl_MacOSXContextImplementation.m"
s = open(path).read()
if "vortex_on_main" in s:
    sys.exit(0)

helper = '''
/* Vortex: AppKit only allows these NSOpenGLContext calls on the main thread. */
static void vortex_on_main(void (^block)(void)) {
	if ([NSThread isMainThread]) block();
	else dispatch_sync(dispatch_get_main_queue(), block);
}
'''
first = s.index("JNIEXPORT")
s = s[:first] + helper + "\n" + s[first:]

def rep(a, b):
    global s
    assert a in s, a
    s = s.replace(a, b)

rep("	[context_info->context update];\n	[pool release];",
    "	NSOpenGLContext *ctx = context_info->context;\n	vortex_on_main(^{ [ctx update]; });\n	[pool release];")
rep("	MacOSXContext *context_info = (MacOSXContext *)(*env)->GetDirectBufferAddress(env, context_handle);\n	[context_info->context clearDrawable];\n	[pool release];",
    "	MacOSXContext *context_info = (MacOSXContext *)(*env)->GetDirectBufferAddress(env, context_handle);\n	NSOpenGLContext *ctx = context_info->context;\n	vortex_on_main(^{ [ctx clearDrawable]; });\n	[pool release];")
rep("		[context_info->context setView: peer_info->window_info->view];",
    "		NSOpenGLContext *ctx = context_info->context;\n		NSView *view = peer_info->window_info->view;\n		vortex_on_main(^{ [ctx setView: view]; });")
open(path, "w").write(s)
print("patched", path)

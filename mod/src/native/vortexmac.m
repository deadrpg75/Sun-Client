// Small macOS helper for Vortex Client (fullscreen + App Nap), for both Intel and Apple Silicon.
// Build: see build.sh. Loaded by com.vortexclient.util.MacNative.
#import <Cocoa/Cocoa.h>
#include <jni.h>

static NSWindow *gameWindow(void) {
    NSWindow *w = [NSApp mainWindow];
    if (!w) w = [NSApp keyWindow];
    if (!w && [[NSApp windows] count] > 0) w = [[NSApp windows] objectAtIndex:0];
    return w;
}

JNIEXPORT jboolean JNICALL Java_com_vortexclient_util_MacNative_hasWindow(JNIEnv *env, jclass cls) {
    return gameWindow() != nil;
}

JNIEXPORT jboolean JNICALL Java_com_vortexclient_util_MacNative_isFullscreen(JNIEnv *env, jclass cls) {
    NSWindow *w = gameWindow();
    return w != nil && ([w styleMask] & NSWindowStyleMaskFullScreen) != 0;
}

// Same as the green window button, done on AppKit's main thread.
JNIEXPORT void JNICALL Java_com_vortexclient_util_MacNative_toggleFullscreen(JNIEnv *env, jclass cls) {
    NSWindow *w = gameWindow();
    if (w) [w performSelectorOnMainThread:@selector(toggleFullScreen:) withObject:nil waitUntilDone:NO];
}

// Keeps App Nap / timer coalescing from throttling the game when it isn't the front window.
JNIEXPORT jboolean JNICALL Java_com_vortexclient_util_MacNative_beginActivity(JNIEnv *env, jclass cls) {
    static id token = nil;
    if (token) return JNI_TRUE;
    token = [[[NSProcessInfo processInfo] beginActivityWithOptions:(NSActivityUserInitiated | NSActivityLatencyCritical)
                                                            reason:@"Playing Minecraft"] retain];
    return token != nil;
}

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

// Retina: LWJGL's OpenGL view doesn't reliably get wantsBestResolutionOpenGLSurface, so its drawable could be
// 1x while the game rendered 2x (or, with Retina off, 2x in fullscreen while the game rendered 1x). Set it to
// what Vortex wants for the game thread's current context's view and refresh the context, on the main thread
// (NSOpenGLContext update must run there on current macOS). Returns a short description for the log.
JNIEXPORT jstring JNICALL Java_com_vortexclient_util_MacNative_refreshContext(JNIEnv *env, jclass cls, jboolean best) {
    NSOpenGLContext *ctx = [NSOpenGLContext currentContext];
    if (!ctx) return (*env)->NewStringUTF(env, "no current context");
    BOOL want = best ? YES : NO;
    __block NSString *info = nil;
    void (^work)(void) = ^{
        NSView *v = [ctx view];
        if (v && [v wantsBestResolutionOpenGLSurface] != want) [v setWantsBestResolutionOpenGLSurface:want];
        [ctx update];
        if (v) {
            NSRect b = [v bounds], px = [v convertRectToBacking:b];
            info = [[NSString stringWithFormat:@"view %.0fx%.0f backing %.0fx%.0f best=%d scale=%.1f",
                     b.size.width, b.size.height, px.size.width, px.size.height, (int)[v wantsBestResolutionOpenGLSurface],
                     [v window] ? [[v window] backingScaleFactor] : 0.0] retain];
        } else info = [@"context has no view" retain];
    };
    if ([NSThread isMainThread]) work(); else dispatch_sync(dispatch_get_main_queue(), work);
    jstring r = (*env)->NewStringUTF(env, [info UTF8String]);
    [info release];
    return r;
}

// The real size of the game's drawable in pixels, as (width << 32) | height, or 0 if unknown.
JNIEXPORT jlong JNICALL Java_com_vortexclient_util_MacNative_backingSize(JNIEnv *env, jclass cls) {
    NSOpenGLContext *ctx = [NSOpenGLContext currentContext];
    if (!ctx) return 0;
    __block jlong r = 0;
    void (^work)(void) = ^{
        NSView *v = [ctx view];
        if (!v) return;
        NSRect px = [v wantsBestResolutionOpenGLSurface] ? [v convertRectToBacking:[v bounds]] : [v bounds];
        r = ((jlong) (long) px.size.width << 32) | ((jlong) (long) px.size.height & 0xFFFFFFFFL);
    };
    if ([NSThread isMainThread]) work(); else dispatch_sync(dispatch_get_main_queue(), work);
    return r;
}

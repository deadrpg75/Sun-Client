// Small macOS helper for Sun Client (fullscreen + App Nap), for both Intel and Apple Silicon.
// Build: see build.sh. Loaded by com.sunclient.util.MacNative.
#import <Cocoa/Cocoa.h>
#import <QuartzCore/QuartzCore.h>
#include <jni.h>
#include <pthread.h>
#import <OpenGL/OpenGL.h>
#import <OpenGL/gl.h>

#import <objc/runtime.h>

// AppKit calls [NSOpenGLContext update] on the main thread by itself whenever the view's surface changes
// (fullscreen animation, Retina switch). If the game thread is drawing at that moment both encode into the same
// Metal command buffer and Apple's driver aborts. So those updates are deferred: the main thread only notes that
// one is wanted, and the game applies it at the start of its next frame (MacNative.flushUpdate) while it waits
// for the main thread, so nothing draws during the update. Updates we ask for ourselves (inside mainSync) and
// ones from other threads run at once. (A per-frame CGL lock was tried first: the game thread re-took it so fast
// that the main thread starved and the window stopped showing new frames when joining a world.)
static IMP origUpdate = NULL;
static volatile int ourCall = 0;
static volatile int updateWanted = 0;

static void vxUpdate(id self, SEL _cmd) {
    if ([NSThread isMainThread] && !ourCall) { updateWanted = 1; return; }
    ((void (*)(id, SEL))origUpdate)(self, _cmd);
}

__attribute__((constructor)) static void vxHookUpdate(void) {
    Method m = class_getInstanceMethod([NSOpenGLContext class], @selector(update));
    if (m && !origUpdate) origUpdate = method_setImplementation(m, (IMP)vxUpdate);
}

// Runs work on the main thread and waits; [context update] inside it runs for real.
static void mainSync(void (^work)(void)) {
    void (^w)(void) = ^{ ourCall++; work(); ourCall--; };
    if ([NSThread isMainThread]) { w(); return; }
    dispatch_sync(dispatch_get_main_queue(), w);
}

// The game thread, between frames: apply AppKit's deferred update, if any.
JNIEXPORT void JNICALL Java_com_sunclient_util_MacNative_flushUpdate(JNIEnv *env, jclass cls) {
    if (!updateWanted) return;
    NSOpenGLContext *ctx = [NSOpenGLContext currentContext];
    if (!ctx) return;
    updateWanted = 0;
    mainSync(^{ [ctx update]; });
}

static NSWindow *gameWindow(void) {
    NSWindow *w = [NSApp mainWindow];
    if (!w) w = [NSApp keyWindow];
    if (!w && [[NSApp windows] count] > 0) w = [[NSApp windows] objectAtIndex:0];
    return w;
}

JNIEXPORT jboolean JNICALL Java_com_sunclient_util_MacNative_hasWindow(JNIEnv *env, jclass cls) {
    return gameWindow() != nil;
}

JNIEXPORT jboolean JNICALL Java_com_sunclient_util_MacNative_isFullscreen(JNIEnv *env, jclass cls) {
    NSWindow *w = gameWindow();
    return w != nil && ([w styleMask] & NSWindowStyleMaskFullScreen) != 0;
}

// Same as the green window button, done on AppKit's main thread.
JNIEXPORT void JNICALL Java_com_sunclient_util_MacNative_toggleFullscreen(JNIEnv *env, jclass cls) {
    NSWindow *w = gameWindow();
    if (w) [w performSelectorOnMainThread:@selector(toggleFullScreen:) withObject:nil waitUntilDone:NO];
}

// Keeps App Nap / timer coalescing from throttling the game when it isn't the front window.
JNIEXPORT jboolean JNICALL Java_com_sunclient_util_MacNative_beginActivity(JNIEnv *env, jclass cls) {
    static id token = nil;
    if (token) return JNI_TRUE;
    token = [[[NSProcessInfo processInfo] beginActivityWithOptions:(NSActivityUserInitiated | NSActivityLatencyCritical)
                                                            reason:@"Playing Minecraft"] retain];
    return token != nil;
}

// Test only: the environment variable SUN_TEST_SURFACE plays a Mac whose surface stays 2x although it was told to be 1x;
// "1" lets reattach repair it, "2" nothing does.
static int badSurface(void) { static int v = -1; if (v < 0) { const char *e = getenv("SUN_TEST_SURFACE"); v = e ? atoi(e) : 0; } return v; }
static BOOL ignored = NO;

// Retina: LWJGL's OpenGL view doesn't reliably get wantsBestResolutionOpenGLSurface, so its drawable could be
// 1x while the game rendered 2x (or, with Retina off, 2x in fullscreen while the game rendered 1x). Set it to
// what Sun wants for the game thread's current context's view and refresh the context, on the main thread
// (NSOpenGLContext update must run there on current macOS). Returns a short description for the log.
JNIEXPORT jstring JNICALL Java_com_sunclient_util_MacNative_refreshContext(JNIEnv *env, jclass cls, jboolean best) {
    NSOpenGLContext *ctx = [NSOpenGLContext currentContext];
    if (!ctx) return (*env)->NewStringUTF(env, "no current context");
    BOOL want = best ? YES : NO;
    __block NSString *info = nil;
    void (^work)(void) = ^{
        NSView *v = [ctx view];
        ignored = !want && badSurface();
        if (v && !ignored && [v wantsBestResolutionOpenGLSurface] != want) [v setWantsBestResolutionOpenGLSurface:want];
        [ctx update];
        if (v) {
            NSRect b = [v bounds], px = [v convertRectToBacking:b];
            info = [[NSString stringWithFormat:@"view %.0fx%.0f backing %.0fx%.0f best=%d scale=%.1f layer=%@ x%.1f %@",
                     b.size.width, b.size.height, px.size.width, px.size.height, (int)[v wantsBestResolutionOpenGLSurface],
                     [v window] ? [[v window] backingScaleFactor] : 0.0,
                     [v layer] ? NSStringFromClass([[v layer] class]) : @"none", [v layer] ? [[v layer] contentsScale] : 0.0,
                     [v layer] ? [[v layer] contentsGravity] : @""] retain];
        } else info = [@"context has no view" retain];
    };
    mainSync(work);
    jstring r = (*env)->NewStringUTF(env, [info UTF8String]);
    [info release];
    return r;
}

// Takes the context off its view and puts it back, which makes a new surface: for when macOS keeps the old size.
JNIEXPORT void JNICALL Java_com_sunclient_util_MacNative_reattach(JNIEnv *env, jclass cls, jboolean best) {
    NSOpenGLContext *ctx = [NSOpenGLContext currentContext];
    if (!ctx) return;
    BOOL want = best ? YES : NO;
    glFinish();
    mainSync(^{
        NSView *v = [ctx view];
        if (!v || (!want && badSurface() == 2)) return;
        ignored = NO;
        [ctx clearDrawable];
        [v setWantsBestResolutionOpenGLSurface:want];
        if ([v layer] && [v window]) [[v layer] setContentsScale:want ? [[v window] backingScaleFactor] : 1.0];
        [ctx setView:v];
        [ctx update];
    });
}

// The game view's size in points, as (width << 32) | height, or 0 if unknown.
JNIEXPORT jlong JNICALL Java_com_sunclient_util_MacNative_viewSize(JNIEnv *env, jclass cls) {
    NSOpenGLContext *ctx = [NSOpenGLContext currentContext];
    if (!ctx) return 0;
    __block jlong r = 0;
    mainSync(^{
        NSView *v = [ctx view];
        if (v) r = ((jlong) (long) [v bounds].size.width << 32) | ((jlong) (long) [v bounds].size.height & 0xFFFFFFFFL);
    });
    return r;
}

// The size the game's drawable should have in pixels, as (width << 32) | height, or 0 if unknown.
JNIEXPORT jlong JNICALL Java_com_sunclient_util_MacNative_backingSize(JNIEnv *env, jclass cls) {
    NSOpenGLContext *ctx = [NSOpenGLContext currentContext];
    if (!ctx) return 0;
    __block jlong r = 0;
    void (^work)(void) = ^{
        NSView *v = [ctx view];
        if (!v) return;
        NSRect px = [v wantsBestResolutionOpenGLSurface] && !ignored ? [v convertRectToBacking:[v bounds]] : [v bounds];
        r = ((jlong) (long) px.size.width << 32) | ((jlong) (long) px.size.height & 0xFFFFFFFFL);
    };
    mainSync(work);
    return r;
}

// ============================================================================ Afterglow (recording)
// H.264 through AVAssetWriter (hardware encoder). Two modes: one file (record), or rolling 2-second segments
// in a folder (shadow rewind) that saveLast() stitches into one file. Frames arrive as BGRA rows bottom-up
// (glReadPixels), are flipped into a pooled CVPixelBuffer on the caller's thread and appended on a serial queue.
#import <AVFoundation/AVFoundation.h>
#import <CoreVideo/CoreVideo.h>

typedef struct {
    AVAssetWriter *writer;
    AVAssetWriterInput *input;
    AVAssetWriterInputPixelBufferAdaptor *adaptor;
    int64_t firstNs;            // first frame of this writer
    int64_t lastPts;            // last appended pts (ns, relative)
} VXWriter;

typedef struct {
    int w, h, outW, outH, fps, kbps, keepSeconds;
    BOOL segmented;
    NSString *path;             // file (record) or folder (segments)
    VXWriter cur;
    NSMutableArray *segments;   // NSString paths, oldest first (segmented)
    NSMutableDictionary *done;  // path -> NSNumber(YES) when finished writing
    int segIndex;
    dispatch_queue_t q;
    BOOL failed;
} VXRec;

static NSString *vxSegPath(VXRec *r) {
    return [r->path stringByAppendingPathComponent:[NSString stringWithFormat:@"seg-%06d.mp4", r->segIndex++]];
}

static BOOL vxOpenWriter(VXRec *r, NSString *file) {
    [[NSFileManager defaultManager] removeItemAtPath:file error:nil];
    NSError *err = nil;
    AVAssetWriter *w = [[AVAssetWriter alloc] initWithURL:[NSURL fileURLWithPath:file] fileType:AVFileTypeMPEG4 error:&err];
    if (!w) return NO;
    NSMutableDictionary *settings = [NSMutableDictionary dictionaryWithDictionary:@{
        AVVideoCodecKey: AVVideoCodecH264, AVVideoWidthKey: @(r->outW), AVVideoHeightKey: @(r->outH),
        AVVideoCompressionPropertiesKey: @{ AVVideoAverageBitRateKey: @(r->kbps * 1000), AVVideoMaxKeyFrameIntervalKey: @(r->fps),
            AVVideoExpectedSourceFrameRateKey: @(r->fps), AVVideoProfileLevelKey: AVVideoProfileLevelH264HighAutoLevel } }];
    if (r->outW != r->w || r->outH != r->h) settings[AVVideoScalingModeKey] = AVVideoScalingModeResizeAspect;
    AVAssetWriterInput *in = [[AVAssetWriterInput alloc] initWithMediaType:AVMediaTypeVideo outputSettings:settings];
    in.expectsMediaDataInRealTime = YES;
    NSDictionary *attrs = @{ (id)kCVPixelBufferPixelFormatTypeKey: @(kCVPixelFormatType_32BGRA),
                             (id)kCVPixelBufferWidthKey: @(r->w), (id)kCVPixelBufferHeightKey: @(r->h) };
    AVAssetWriterInputPixelBufferAdaptor *ad = [[AVAssetWriterInputPixelBufferAdaptor alloc] initWithAssetWriterInput:in sourcePixelBufferAttributes:attrs];
    if (![w canAddInput:in]) { [ad release]; [in release]; [w release]; return NO; }
    [w addInput:in];
    if (![w startWriting]) { [ad release]; [in release]; [w release]; return NO; }
    [w startSessionAtSourceTime:kCMTimeZero];
    r->cur.writer = w; r->cur.input = in; r->cur.adaptor = ad; r->cur.firstNs = -1; r->cur.lastPts = -1;
    return YES;
}

/** Finishes the current writer; `wait` blocks until the file is complete. Runs on r->q. */
static void vxCloseWriter(VXRec *r, BOOL wait, NSString *file) {
    if (!r->cur.writer) return;
    AVAssetWriter *w = r->cur.writer; AVAssetWriterInput *in = r->cur.input; AVAssetWriterInputPixelBufferAdaptor *ad = r->cur.adaptor;
    r->cur.writer = nil; r->cur.input = nil; r->cur.adaptor = nil;
    BOOL empty = r->cur.lastPts < 0;
    [in markAsFinished];
    dispatch_semaphore_t sem = dispatch_semaphore_create(0);
    NSMutableDictionary *done = r->done;
    if (empty) [w cancelWriting];
    void (^finished)(void) = ^{
        if (file && done) @synchronized (done) { done[file] = @(!empty); }
        [ad release]; [in release]; [w release];
        dispatch_semaphore_signal(sem);
    };
    if (empty) finished(); else [w finishWritingWithCompletionHandler:finished];
    if (wait) dispatch_semaphore_wait(sem, dispatch_time(DISPATCH_TIME_NOW, 5 * NSEC_PER_SEC));
    dispatch_release(sem);
}

static void vxRotate(VXRec *r) {
    NSString *old = [r->segments lastObject];
    vxCloseWriter(r, NO, old);
    // drop segments older than the window
    int keep = (int) ceil(r->keepSeconds / 2.0) + 2;
    while ((int) [r->segments count] > keep) {
        NSString *p = [[r->segments objectAtIndex:0] retain];
        [r->segments removeObjectAtIndex:0];
        BOOL fin; @synchronized (r->done) { fin = r->done[p] != nil; [r->done removeObjectForKey:p]; }
        [[NSFileManager defaultManager] removeItemAtPath:p error:nil];
        [p release];
    }
    NSString *next = vxSegPath(r);
    [r->segments addObject:next];
    if (!vxOpenWriter(r, next)) r->failed = YES;
}

JNIEXPORT jlong JNICALL Java_com_sunclient_util_MacNative_recOpen(JNIEnv *env, jclass cls, jstring jpath, jboolean segmented,
        jint w, jint h, jint outW, jint outH, jint fps, jint kbps, jint keepSeconds) {
    const char *cp = (*env)->GetStringUTFChars(env, jpath, NULL);
    NSString *path = [[NSString stringWithUTF8String:cp] retain];
    (*env)->ReleaseStringUTFChars(env, jpath, cp);
    VXRec *r = calloc(1, sizeof(VXRec));
    r->w = w; r->h = h; r->outW = outW & ~1; r->outH = outH & ~1; r->fps = fps; r->kbps = kbps; r->keepSeconds = keepSeconds;
    r->segmented = segmented; r->path = path;
    r->q = dispatch_queue_create("sun.afterglow", DISPATCH_QUEUE_SERIAL);
    BOOL ok;
    if (segmented) {
        [[NSFileManager defaultManager] removeItemAtPath:path error:nil];
        [[NSFileManager defaultManager] createDirectoryAtPath:path withIntermediateDirectories:YES attributes:nil error:nil];
        r->segments = [[NSMutableArray alloc] init];
        r->done = [[NSMutableDictionary alloc] init];
        NSString *first = vxSegPath(r);
        [r->segments addObject:first];
        ok = vxOpenWriter(r, first);
    } else {
        [[NSFileManager defaultManager] createDirectoryAtPath:[path stringByDeletingLastPathComponent] withIntermediateDirectories:YES attributes:nil error:nil];
        ok = vxOpenWriter(r, path);
    }
    if (!ok) { dispatch_release(r->q); [path release]; [r->segments release]; [r->done release]; free(r); return 0; }
    return (jlong) (intptr_t) r;
}

/** One frame: `pixels` is a direct buffer of h rows of `stride` bytes, bottom row first (glReadPixels). */
JNIEXPORT jboolean JNICALL Java_com_sunclient_util_MacNative_recFrame(JNIEnv *env, jclass cls, jlong handle, jobject pixels, jint stride, jlong timeNs) {
    VXRec *r = (VXRec *) (intptr_t) handle;
    if (!r || r->failed) return JNI_FALSE;
    const uint8_t *src = (*env)->GetDirectBufferAddress(env, pixels);
    if (!src) return JNI_FALSE;
    __block CVPixelBufferRef pb = NULL;
    __block BOOL ready = NO;
    dispatch_sync(r->q, ^{
        if (r->segmented && r->cur.firstNs >= 0 && timeNs - r->cur.firstNs >= 2000000000LL) vxRotate(r);
        if (r->cur.writer && r->cur.input.readyForMoreMediaData && r->cur.adaptor.pixelBufferPool) {
            ready = CVPixelBufferPoolCreatePixelBuffer(NULL, r->cur.adaptor.pixelBufferPool, &pb) == kCVReturnSuccess;
        }
    });
    if (!ready || !pb) return JNI_FALSE;          // encoder busy: drop this frame
    CVPixelBufferLockBaseAddress(pb, 0);
    uint8_t *dst = CVPixelBufferGetBaseAddress(pb);
    size_t dbpr = CVPixelBufferGetBytesPerRow(pb), row = (size_t) r->w * 4;
    for (int y = 0; y < r->h; y++) memcpy(dst + (size_t) y * dbpr, src + (size_t) (r->h - 1 - y) * stride, row);
    CVPixelBufferUnlockBaseAddress(pb, 0);
    dispatch_async(r->q, ^{
        if (r->cur.writer && r->cur.writer.status == AVAssetWriterStatusWriting) {
            if (r->cur.firstNs < 0) r->cur.firstNs = timeNs;
            int64_t pts = timeNs - r->cur.firstNs;
            if (pts > r->cur.lastPts) {
                if ([r->cur.adaptor appendPixelBuffer:pb withPresentationTime:CMTimeMake(pts, 1000000000)]) r->cur.lastPts = pts;
            }
        } else if (r->cur.writer && r->cur.writer.status == AVAssetWriterStatusFailed) {
            r->failed = YES;
        }
        CVPixelBufferRelease(pb);
    });
    return JNI_TRUE;
}

/** Shadow rewind: writes the last `seconds` into `out` (blocks until done; call off the game thread). */
JNIEXPORT jboolean JNICALL Java_com_sunclient_util_MacNative_recSaveLast(JNIEnv *env, jclass cls, jlong handle, jstring jout, jint seconds) {
    VXRec *r = (VXRec *) (intptr_t) handle;
    if (!r || !r->segmented) return JNI_FALSE;
    const char *cp = (*env)->GetStringUTFChars(env, jout, NULL);
    NSString *out = [NSString stringWithUTF8String:cp];
    (*env)->ReleaseStringUTFChars(env, jout, cp);
    __block NSArray *files = nil;
    dispatch_sync(r->q, ^{
        NSString *cur = [r->segments lastObject];
        vxCloseWriter(r, YES, cur);                  // finish the segment being written, then start a new one
        files = [[NSArray arrayWithArray:r->segments] retain];
        NSString *next = vxSegPath(r);
        [r->segments addObject:next];
        if (!vxOpenWriter(r, next)) r->failed = YES;
    });
    // wait for earlier segments still finishing
    for (int i = 0; i < 50; i++) {
        BOOL all = YES;
        @synchronized (r->done) { for (NSString *f in files) if (!r->done[f]) { all = NO; break; } }
        if (all) break;
        usleep(100000);
    }
    AVMutableComposition *comp = [AVMutableComposition composition];
    AVMutableCompositionTrack *track = [comp addMutableTrackWithMediaType:AVMediaTypeVideo preferredTrackID:kCMPersistentTrackID_Invalid];
    CMTime cursor = kCMTimeZero;
    for (NSString *f in files) {
        NSNumber *ok; @synchronized (r->done) { ok = r->done[f]; }
        if (![ok boolValue]) continue;
        AVURLAsset *a = [AVURLAsset URLAssetWithURL:[NSURL fileURLWithPath:f] options:nil];
        NSArray *tracks = [a tracksWithMediaType:AVMediaTypeVideo];
        if ([tracks count] == 0) continue;
        CMTimeRange range = CMTimeRangeMake(kCMTimeZero, a.duration);
        if ([track insertTimeRange:range ofTrack:[tracks objectAtIndex:0] atTime:cursor error:nil]) cursor = CMTimeAdd(cursor, a.duration);
    }
    [files release];
    if (CMTimeGetSeconds(cursor) <= 0) return JNI_FALSE;
    CMTime want = CMTimeMakeWithSeconds(seconds, 600);
    CMTime start = CMTimeCompare(cursor, want) > 0 ? CMTimeSubtract(cursor, want) : kCMTimeZero;
    AVAssetExportSession *ex = [[AVAssetExportSession alloc] initWithAsset:comp presetName:AVAssetExportPresetPassthrough];
    [[NSFileManager defaultManager] createDirectoryAtPath:[out stringByDeletingLastPathComponent] withIntermediateDirectories:YES attributes:nil error:nil];
    [[NSFileManager defaultManager] removeItemAtPath:out error:nil];
    ex.outputURL = [NSURL fileURLWithPath:out];
    ex.outputFileType = AVFileTypeMPEG4;
    ex.timeRange = CMTimeRangeFromTimeToTime(start, cursor);
    dispatch_semaphore_t sem = dispatch_semaphore_create(0);
    [ex exportAsynchronouslyWithCompletionHandler:^{ dispatch_semaphore_signal(sem); }];
    dispatch_semaphore_wait(sem, dispatch_time(DISPATCH_TIME_NOW, 60 * NSEC_PER_SEC));
    dispatch_release(sem);
    BOOL ok = ex.status == AVAssetExportSessionStatusCompleted;
    [ex release];
    return ok ? JNI_TRUE : JNI_FALSE;
}

/** Stops: a recording is finished into its file; a shadow buffer's segments are deleted. */
JNIEXPORT void JNICALL Java_com_sunclient_util_MacNative_recClose(JNIEnv *env, jclass cls, jlong handle) {
    VXRec *r = (VXRec *) (intptr_t) handle;
    if (!r) return;
    dispatch_sync(r->q, ^{ vxCloseWriter(r, YES, r->segmented ? [r->segments lastObject] : nil); });
    if (r->segmented) [[NSFileManager defaultManager] removeItemAtPath:r->path error:nil];
    dispatch_release(r->q);
    [r->path release]; [r->segments release]; [r->done release];
    free(r);
}

// ------------------------------------------------------------------ the music's sound (Skybeat moves to the beat)
//
// macOS 14.2+: a tap on the sound of the music player's processes only (never the microphone, never other apps). It is
// read through a private device that only this process sees, mixed to mono into a short ring in memory, and thrown away
// once the beat was measured. macOS asks the user first; without permission the tap is silent.
#import <CoreAudio/CoreAudio.h>
#import <CoreAudio/AudioHardwareTapping.h>
#import <CoreAudio/CATapDescription.h>
#include <stdatomic.h>

#define EAR_RING 32768
static float earRing[EAR_RING];
static _Atomic uint64_t earWrote;
static uint64_t earRead;
static AudioObjectID earTap, earDevice;
static AudioDeviceIOProcID earProc;
static double earRate;

static OSStatus earIn(AudioObjectID d, const AudioTimeStamp *now, const AudioBufferList *in, const AudioTimeStamp *it,
                      AudioBufferList *out, const AudioTimeStamp *ot, void *user) {
    if (!in || in->mNumberBuffers < 1 || !in->mBuffers[0].mData) return 0;
    const AudioBuffer *b = &in->mBuffers[0];
    UInt32 ch = b->mNumberChannels ? b->mNumberChannels : 1, n = b->mDataByteSize / sizeof(float) / ch;
    const float *p = b->mData;
    uint64_t w = atomic_load_explicit(&earWrote, memory_order_relaxed);
    for (UInt32 i = 0; i < n; i++, p += ch) earRing[(w + i) % EAR_RING] = ch > 1 ? (p[0] + p[1]) * 0.5f : p[0];
    atomic_store_explicit(&earWrote, w + n, memory_order_release);
    return 0;
}

static void earStop(void) {
    if (@available(macOS 14.2, *)) {
        if (earDevice && earProc) { AudioDeviceStop(earDevice, earProc); AudioDeviceDestroyIOProcID(earDevice, earProc); }
        if (earDevice) AudioHardwareDestroyAggregateDevice(earDevice);
        if (earTap) AudioHardwareDestroyProcessTap(earTap);
    }
    earProc = NULL; earDevice = 0; earTap = 0;
}

/** Listens to the app with this bundle id: 1 = listening, 0 = the app makes no sound yet, -1 = this macOS can't, below = an error. */
JNIEXPORT jint JNICALL Java_com_sunclient_util_MacNative_earOpen(JNIEnv *env, jclass cls, jstring jbundle) {
    if (@available(macOS 14.2, *)) {
        @autoreleasepool {
            earStop();
            const char *c = (*env)->GetStringUTFChars(env, jbundle, NULL);
            NSString *want = [NSString stringWithUTF8String:c];
            (*env)->ReleaseStringUTFChars(env, jbundle, c);
            AudioObjectPropertyAddress at = {kAudioHardwarePropertyProcessObjectList, kAudioObjectPropertyScopeGlobal, kAudioObjectPropertyElementMain};
            UInt32 size = 0;
            if (AudioObjectGetPropertyDataSize(kAudioObjectSystemObject, &at, 0, NULL, &size) || !size) return 0;
            AudioObjectID *ids = malloc(size);
            NSMutableArray *mine = [NSMutableArray array];
            if (!AudioObjectGetPropertyData(kAudioObjectSystemObject, &at, 0, NULL, &size, ids)) {
                for (UInt32 i = 0; i < size / sizeof(AudioObjectID); i++) {
                    CFStringRef id = NULL;
                    UInt32 s = sizeof(id);
                    AudioObjectPropertyAddress b = {kAudioProcessPropertyBundleID, kAudioObjectPropertyScopeGlobal, kAudioObjectPropertyElementMain};
                    if (AudioObjectGetPropertyData(ids[i], &b, 0, NULL, &s, &id) || !id) continue;
                    if ([(NSString *) id hasPrefix:want]) [mine addObject:@(ids[i])];         // the app and its helpers
                    CFRelease(id);
                }
            }
            free(ids);
            if (!mine.count) return 0;
            CATapDescription *d = [[[NSClassFromString(@"CATapDescription") alloc] initStereoMixdownOfProcesses:mine] autorelease];
            if (!d) return -1;
            d.name = @"Sun Client Skybeat";
            d.privateTap = YES;
            d.muteBehavior = CATapUnmuted;
            OSStatus e = AudioHardwareCreateProcessTap(d, &earTap);
            if (e || !earTap) { earStop(); return -2; }
            AudioStreamBasicDescription f = {0};
            size = sizeof(f);
            AudioObjectPropertyAddress fa = {kAudioTapPropertyFormat, kAudioObjectPropertyScopeGlobal, kAudioObjectPropertyElementMain};
            AudioObjectGetPropertyData(earTap, &fa, 0, NULL, &size, &f);
            if (f.mFormatID != kAudioFormatLinearPCM || !(f.mFormatFlags & kAudioFormatFlagIsFloat) || f.mBitsPerChannel != 32) { earStop(); return -3; }
            earRate = f.mSampleRate > 0 ? f.mSampleRate : 48000;
            // only the tap goes into the device: no microphone or other input can end up in it
            NSDictionary *dev = @{@kAudioAggregateDeviceNameKey: @"Sun Client Skybeat", @kAudioAggregateDeviceUIDKey: [[NSUUID UUID] UUIDString],
                    @kAudioAggregateDeviceIsPrivateKey: @YES, @kAudioAggregateDeviceTapAutoStartKey: @NO,
                    @kAudioAggregateDeviceTapListKey: @[@{@kAudioSubTapUIDKey: d.UUID.UUIDString, @kAudioSubTapDriftCompensationKey: @YES}]};
            if (AudioHardwareCreateAggregateDevice((CFDictionaryRef) dev, &earDevice)) { earDevice = 0; earStop(); return -4; }
            earRead = atomic_load(&earWrote);
            if (AudioDeviceCreateIOProcID(earDevice, earIn, NULL, &earProc) || AudioDeviceStart(earDevice, earProc)) { earStop(); return -5; }
            return 1;
        }
    }
    return -1;
}

JNIEXPORT jint JNICALL Java_com_sunclient_util_MacNative_earRate(JNIEnv *env, jclass cls) { return (jint) earRate; }

JNIEXPORT jint JNICALL Java_com_sunclient_util_MacNative_earRead(JNIEnv *env, jclass cls, jfloatArray into) {
    uint64_t w = atomic_load_explicit(&earWrote, memory_order_acquire);
    jsize max = (*env)->GetArrayLength(env, into);
    if (w - earRead > (uint64_t) max) earRead = w - max;                 // too late for the older ones
    jsize n = (jsize) (w - earRead), first = (jsize) (EAR_RING - earRead % EAR_RING);
    if (first > n) first = n;
    if (first > 0) (*env)->SetFloatArrayRegion(env, into, 0, first, earRing + earRead % EAR_RING);
    if (n > first) (*env)->SetFloatArrayRegion(env, into, first, n - first, earRing);
    earRead = w;
    return n;
}

JNIEXPORT void JNICALL Java_com_sunclient_util_MacNative_earClose(JNIEnv *env, jclass cls) { @autoreleasepool { earStop(); } }

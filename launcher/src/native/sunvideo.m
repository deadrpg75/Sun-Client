// Decodes the Home background video with AVFoundation (hardware H.264), frame by frame, for the launcher's HomeVideo.
// Frames come out as 32-bit BGRA, which on little-endian machines is exactly Java's int ARGB / RGB pixel layout.
#import <AVFoundation/AVFoundation.h>
#import <CoreVideo/CoreVideo.h>
#include <jni.h>
#include <string.h>

typedef struct {
    AVURLAsset *asset;
    AVAssetTrack *track;
    AVAssetReader *reader;
    AVAssetReaderTrackOutput *output;
    int w, h;
} Video;

static BOOL startReader(Video *v) {
    @autoreleasepool {
        NSError *err = nil;
        AVAssetReader *r = [[AVAssetReader alloc] initWithAsset:v->asset error:&err];
        if (!r) return NO;
        NSDictionary *settings = @{(id)kCVPixelBufferPixelFormatTypeKey: @(kCVPixelFormatType_32BGRA)};
        AVAssetReaderTrackOutput *o = [[AVAssetReaderTrackOutput alloc] initWithTrack:v->track outputSettings:settings];
        o.alwaysCopiesSampleData = NO;
        if (![r canAddOutput:o]) { [o release]; [r release]; return NO; }
        [r addOutput:o];
        if (![r startReading]) { [o release]; [r release]; return NO; }
        if (v->reader) { [v->reader cancelReading]; [v->reader release]; }
        if (v->output) [v->output release];
        v->reader = r;
        v->output = o;
        return YES;
    }
}

JNIEXPORT jlong JNICALL Java_com_vortexclient_launcher_HomeVideo_open(JNIEnv *env, jclass c, jstring path) {
    @autoreleasepool {
        const char *p = (*env)->GetStringUTFChars(env, path, NULL);
        NSURL *url = [NSURL fileURLWithPath:[NSString stringWithUTF8String:p]];
        (*env)->ReleaseStringUTFChars(env, path, p);
        AVURLAsset *asset = [[AVURLAsset alloc] initWithURL:url options:nil];
        NSArray *tracks = [asset tracksWithMediaType:AVMediaTypeVideo];
        if (tracks.count == 0) { [asset release]; return 0; }
        Video *v = calloc(1, sizeof(Video));
        v->asset = asset;
        v->track = [tracks[0] retain];
        CGSize size = v->track.naturalSize;
        v->w = (int) size.width;
        v->h = (int) size.height;
        if (!startReader(v)) { [v->track release]; [asset release]; free(v); return 0; }
        return (jlong) (intptr_t) v;
    }
}

/** Width << 16 | height. */
JNIEXPORT jint JNICALL Java_com_vortexclient_launcher_HomeVideo_size(JNIEnv *env, jclass c, jlong h) {
    Video *v = (Video *) (intptr_t) h;
    return v ? (v->w << 16) | v->h : 0;
}

/**
 * Copies the next frame into dst (w * h ints) and returns its time in ms. At the end it starts over, so the frame
 * after the last one is the first again (its time goes back to 0). -1 on failure.
 */
JNIEXPORT jlong JNICALL Java_com_vortexclient_launcher_HomeVideo_next(JNIEnv *env, jclass c, jlong h, jintArray dst) {
    Video *v = (Video *) (intptr_t) h;
    if (!v) return -1;
    @autoreleasepool {
        CMSampleBufferRef sb = [v->output copyNextSampleBuffer];
        if (!sb) {
            if (!startReader(v)) return -1;
            sb = [v->output copyNextSampleBuffer];
            if (!sb) return -1;
        }
        CVImageBufferRef img = CMSampleBufferGetImageBuffer(sb);
        jlong ms = -1;
        if (img) {
            CMTime t = CMSampleBufferGetPresentationTimeStamp(sb);
            ms = (jlong) (CMTimeGetSeconds(t) * 1000.0 + 0.5);
            CVPixelBufferLockBaseAddress(img, kCVPixelBufferLock_ReadOnly);
            int w = (int) CVPixelBufferGetWidth(img), hh = (int) CVPixelBufferGetHeight(img);
            size_t row = CVPixelBufferGetBytesPerRow(img);
            const unsigned char *src = CVPixelBufferGetBaseAddress(img);
            jsize n = (*env)->GetArrayLength(env, dst);
            int cw = w < v->w ? w : v->w, ch = hh < v->h ? hh : v->h;
            if (src && n >= v->w * v->h) {
                jint *out = (*env)->GetPrimitiveArrayCritical(env, dst, NULL);
                if (out) {
                    for (int y = 0; y < ch; y++) memcpy(out + (size_t) y * v->w, src + row * y, (size_t) cw * 4);
                    (*env)->ReleasePrimitiveArrayCritical(env, dst, out, 0);
                }
            }
            CVPixelBufferUnlockBaseAddress(img, kCVPixelBufferLock_ReadOnly);
        }
        CFRelease(sb);
        return ms;
    }
}

JNIEXPORT void JNICALL Java_com_vortexclient_launcher_HomeVideo_close(JNIEnv *env, jclass c, jlong h) {
    Video *v = (Video *) (intptr_t) h;
    if (!v) return;
    @autoreleasepool {
        if (v->reader) { [v->reader cancelReading]; [v->reader release]; }
        if (v->output) [v->output release];
        [v->track release];
        [v->asset release];
    }
    free(v);
}

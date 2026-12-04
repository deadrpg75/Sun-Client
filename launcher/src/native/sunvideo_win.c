// Decodes the Home background video with Media Foundation (Windows' own H.264 decoder) for the launcher's HomeVideo.
// The source reader's video processor converts to RGB32 (B, G, R, X bytes = Java's int RGB on x86/x64).
// Built by build.sh with mingw-w64: x86_64-w64-mingw32-gcc → ../main/resources/natives/sunvideo.dll
#define COBJMACROS
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <mfapi.h>
#include <mfidl.h>
#include <mfreadwrite.h>
#include <mferror.h>
#include <propvarutil.h>
#include <jni.h>
#include <string.h>

static const GUID TIME_FORMAT = {0};                 // GUID_NULL: positions in 100 ns units

typedef struct {
    IMFSourceReader *reader;
    int w, h;        // the picture (what Java gets)
    int fw, fh;      // the decoded frame (may be padded, e.g. 1088 rows)
    LONG stride;     // default stride of the output type (negative = bottom-up)
} Video;

static void com(void) {
    static volatile LONG started = 0;
    CoInitializeEx(NULL, COINIT_MULTITHREADED);       // per thread; S_FALSE / RPC_E_CHANGED_MODE are fine
    if (InterlockedCompareExchange(&started, 1, 0) == 0) MFStartup(MF_VERSION, MFSTARTUP_LITE);
}

static void frameSize(IMFMediaType *t, int *w, int *h) {
    UINT64 v = 0;
    if (SUCCEEDED(IMFMediaType_GetUINT64(t, &MF_MT_FRAME_SIZE, &v))) { *w = (int) (v >> 32); *h = (int) (v & 0xFFFFFFFF); }
}

JNIEXPORT jlong JNICALL Java_com_vortexclient_launcher_HomeVideo_open(JNIEnv *env, jclass c, jstring path) {
    com();
    const jchar *p = (*env)->GetStringChars(env, path, NULL);
    jsize n = (*env)->GetStringLength(env, path);
    WCHAR *url = calloc(n + 1, sizeof(WCHAR));
    memcpy(url, p, n * sizeof(WCHAR));
    (*env)->ReleaseStringChars(env, path, p);

    IMFAttributes *attr = NULL;
    IMFSourceReader *r = NULL;
    MFCreateAttributes(&attr, 2);
    IMFAttributes_SetUINT32(attr, &MF_SOURCE_READER_ENABLE_VIDEO_PROCESSING, TRUE);   // lets it hand out RGB32
    HRESULT hr = MFCreateSourceReaderFromURL(url, attr, &r);
    IMFAttributes_Release(attr);
    free(url);
    if (FAILED(hr)) return 0;

    IMFSourceReader_SetStreamSelection(r, (DWORD) MF_SOURCE_READER_ALL_STREAMS, FALSE);
    IMFSourceReader_SetStreamSelection(r, (DWORD) MF_SOURCE_READER_FIRST_VIDEO_STREAM, TRUE);

    Video *v = calloc(1, sizeof(Video));
    v->reader = r;
    IMFMediaType *native = NULL;
    if (SUCCEEDED(IMFSourceReader_GetNativeMediaType(r, (DWORD) MF_SOURCE_READER_FIRST_VIDEO_STREAM, 0, &native))) {
        frameSize(native, &v->w, &v->h);
        IMFMediaType_Release(native);
    }

    IMFMediaType *want = NULL;
    MFCreateMediaType(&want);
    IMFMediaType_SetGUID(want, &MF_MT_MAJOR_TYPE, &MFMediaType_Video);
    IMFMediaType_SetGUID(want, &MF_MT_SUBTYPE, &MFVideoFormat_RGB32);
    hr = IMFSourceReader_SetCurrentMediaType(r, (DWORD) MF_SOURCE_READER_FIRST_VIDEO_STREAM, NULL, want);
    IMFMediaType_Release(want);
    IMFMediaType *cur = NULL;
    if (FAILED(hr) || FAILED(IMFSourceReader_GetCurrentMediaType(r, (DWORD) MF_SOURCE_READER_FIRST_VIDEO_STREAM, &cur))) {
        IMFSourceReader_Release(r);
        free(v);
        return 0;
    }
    frameSize(cur, &v->fw, &v->fh);
    UINT32 st = 0;
    v->stride = SUCCEEDED(IMFMediaType_GetUINT32(cur, &MF_MT_DEFAULT_STRIDE, &st)) ? (LONG) st : v->fw * 4;
    IMFMediaType_Release(cur);
    if (v->w <= 0 || v->h <= 0) { v->w = v->fw; v->h = v->fh; }
    if (v->fw <= 0 || v->fh <= 0) { IMFSourceReader_Release(r); free(v); return 0; }
    if (v->w > v->fw) v->w = v->fw;
    if (v->h > v->fh) v->h = v->fh;
    return (jlong) (intptr_t) v;
}

/** Width << 16 | height. */
JNIEXPORT jint JNICALL Java_com_vortexclient_launcher_HomeVideo_size(JNIEnv *env, jclass c, jlong h) {
    Video *v = (Video *) (intptr_t) h;
    return v ? (v->w << 16) | v->h : 0;
}

static IMFSample *read(Video *v, LONGLONG *ts, int *ended) {
    DWORD flags = 0;
    IMFSample *s = NULL;
    *ended = 0;
    for (int tries = 0; tries < 64; tries++) {               // skip stream ticks / format notes without a sample
        HRESULT hr = IMFSourceReader_ReadSample(v->reader, (DWORD) MF_SOURCE_READER_FIRST_VIDEO_STREAM, 0, NULL, &flags, ts, &s);
        if (FAILED(hr)) return NULL;
        if (flags & MF_SOURCE_READERF_ENDOFSTREAM) { if (s) IMFSample_Release(s); *ended = 1; return NULL; }
        if (flags & MF_SOURCE_READERF_CURRENTMEDIATYPECHANGED) {
            IMFMediaType *cur = NULL;
            if (SUCCEEDED(IMFSourceReader_GetCurrentMediaType(v->reader, (DWORD) MF_SOURCE_READER_FIRST_VIDEO_STREAM, &cur))) {
                frameSize(cur, &v->fw, &v->fh);
                UINT32 st = 0;
                v->stride = SUCCEEDED(IMFMediaType_GetUINT32(cur, &MF_MT_DEFAULT_STRIDE, &st)) ? (LONG) st : v->fw * 4;
                IMFMediaType_Release(cur);
            }
        }
        if (s) return s;
    }
    return NULL;
}

/**
 * Copies the next frame into dst (w * h ints) and returns its time in ms. At the end it seeks back to the start, so
 * the frame after the last one is the first again (its time goes back to 0). -1 on failure.
 */
JNIEXPORT jlong JNICALL Java_com_vortexclient_launcher_HomeVideo_next(JNIEnv *env, jclass c, jlong h, jintArray dst) {
    Video *v = (Video *) (intptr_t) h;
    if (!v) return -1;
    com();
    LONGLONG ts = 0;
    int ended = 0;
    IMFSample *s = read(v, &ts, &ended);
    if (!s && ended) {
        PROPVARIANT pos;
        PropVariantInit(&pos);
        pos.vt = VT_I8;
        pos.hVal.QuadPart = 0;
        HRESULT hr = IMFSourceReader_SetCurrentPosition(v->reader, &TIME_FORMAT, &pos);
        PropVariantClear(&pos);
        if (FAILED(hr)) return -1;
        s = read(v, &ts, &ended);
    }
    if (!s) return -1;

    jlong ms = -1;
    IMFMediaBuffer *buf = NULL;
    if (SUCCEEDED(IMFSample_GetBufferByIndex(s, 0, &buf))) {
        jsize n = (*env)->GetArrayLength(env, dst);
        IMF2DBuffer *b2 = NULL;
        BYTE *row0 = NULL, *base = NULL;
        LONG pitch = 0;
        DWORD len = 0;
        int locked2d = 0;
        if (SUCCEEDED(IMFMediaBuffer_QueryInterface(buf, &IID_IMF2DBuffer, (void **) &b2)) && SUCCEEDED(IMF2DBuffer_Lock2D(b2, &row0, &pitch))) {
            locked2d = 1;                                   // row0 = top row, pitch < 0 when bottom-up
        } else if (SUCCEEDED(IMFMediaBuffer_Lock(buf, &base, NULL, &len))) {
            pitch = v->stride;
            LONG need = v->fw * 4, have = len && v->fh ? (LONG) (len / (DWORD) v->fh) : need;
            if ((pitch < 0 ? -pitch : pitch) < need)        // some decoders (Wine's) report the stride in pixels
                pitch = pitch < 0 ? -(have >= need ? have : need) : (have >= need ? have : need);
            row0 = pitch < 0 ? base + (size_t) (-pitch) * (v->fh - 1) : base;
        }
        if (row0 && n >= v->w * v->h) {
            jint *out = (*env)->GetPrimitiveArrayCritical(env, dst, NULL);
            if (out) {
                for (int y = 0; y < v->h; y++) memcpy(out + (size_t) y * v->w, row0 + (LONG_PTR) pitch * y, (size_t) v->w * 4);
                (*env)->ReleasePrimitiveArrayCritical(env, dst, out, 0);
                ms = (jlong) (ts / 10000);                   // 100 ns units
            }
        }
        if (locked2d) IMF2DBuffer_Unlock2D(b2);
        else if (base) IMFMediaBuffer_Unlock(buf);
        if (b2) IMF2DBuffer_Release(b2);
        IMFMediaBuffer_Release(buf);
    }
    IMFSample_Release(s);
    return ms;
}

JNIEXPORT void JNICALL Java_com_vortexclient_launcher_HomeVideo_close(JNIEnv *env, jclass c, jlong h) {
    Video *v = (Video *) (intptr_t) h;
    if (!v) return;
    if (v->reader) IMFSourceReader_Release(v->reader);
    free(v);
}

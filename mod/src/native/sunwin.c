// Sun Client's Windows helper for the 1.8.9 mod (util/WinNative):
//  - High resolution: makes the game process DPI aware before the window exists, so Windows stops stretching
//    the game's bitmap at 125 / 150 % display scaling.
//  - Borderless fullscreen: the game window over its whole monitor.
//  - Afterglow: H.264 recording with Media Foundation's sink writer (Windows' own encoder, hardware when there
//    is one). Frames come from glReadPixels (BGRA, bottom-up); they are flipped and scaled here to RGB32.
//    Shadow rewind writes rolling 2 s segments; saving remuxes the last ones into one MP4 without re-encoding.
// Built by build.sh with mingw-w64 → ../main/resources/natives/sunwin.dll
#define COBJMACROS
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <mfapi.h>
#include <mfidl.h>
#include <mfreadwrite.h>
#include <mferror.h>
#include <jni.h>
#include <stdio.h>
#include <string.h>

// ------------------------------------------------------------------ DPI

typedef BOOL (WINAPI *SetCtxFn)(HANDLE);
typedef HRESULT (WINAPI *SetAwareFn)(int);

JNIEXPORT jint JNICALL Java_com_sunclient_util_WinNative_dpiAware(JNIEnv *env, jclass c) {
    HMODULE u = GetModuleHandleW(L"user32.dll");
    SetCtxFn ctx = u ? (SetCtxFn) GetProcAddress(u, "SetProcessDpiAwarenessContext") : NULL;
    if (ctx && ctx((HANDLE) (LONG_PTR) -4)) return 2;                    // per monitor v2 (Windows 10 1703+)
    HMODULE sh = LoadLibraryW(L"shcore.dll");
    SetAwareFn aware = sh ? (SetAwareFn) GetProcAddress(sh, "SetProcessDpiAwareness") : NULL;
    if (aware && SUCCEEDED(aware(2))) return 1;                          // per monitor (Windows 8.1)
    return SetProcessDPIAware() ? 1 : 0;                                 // system aware (Vista+)
}

/** The main display's scale in percent (100, 125, 150...). */
JNIEXPORT jint JNICALL Java_com_sunclient_util_WinNative_displayScale(JNIEnv *env, jclass c) {
    HDC dc = GetDC(NULL);
    int dpi = dc ? GetDeviceCaps(dc, LOGPIXELSX) : 96;
    if (dc) ReleaseDC(NULL, dc);
    return dpi * 100 / 96;
}

JNIEXPORT jboolean JNICALL Java_com_sunclient_util_WinNative_ping(JNIEnv *env, jclass c) { return JNI_TRUE; }

// ------------------------------------------------------------------ borderless fullscreen

static HWND gameWindow;
static LONG_PTR oldStyle, oldEx;
static WINDOWPLACEMENT oldPlace;

static BOOL CALLBACK findGame(HWND w, LPARAM out) {
    DWORD pid = 0;
    WCHAR cls[32];
    GetWindowThreadProcessId(w, &pid);
    if (pid == GetCurrentProcessId() && IsWindowVisible(w) && GetClassNameW(w, cls, 32) && !lstrcmpW(cls, L"LWJGL")) {
        *(HWND *) out = w;
        return FALSE;
    }
    return TRUE;
}

/** The game window over the whole monitor it is on. The size comes from Windows now, not from when the game started. */
static BOOL cover(HWND w) {
    MONITORINFO mi = { sizeof mi };
    RECT r;
    if (!GetMonitorInfoW(MonitorFromWindow(w, MONITOR_DEFAULTTONEAREST), &mi)) return FALSE;
    LONG_PTR style = GetWindowLongPtrW(w, GWL_STYLE), want = (style & ~(LONG_PTR) (WS_OVERLAPPEDWINDOW | WS_MAXIMIZE)) | WS_POPUP;
    LONG_PTR ex = GetWindowLongPtrW(w, GWL_EXSTYLE), wantEx = ex & ~(LONG_PTR) (WS_EX_WINDOWEDGE | WS_EX_CLIENTEDGE | WS_EX_DLGMODALFRAME);
    if (style != want) SetWindowLongPtrW(w, GWL_STYLE, want);
    if (ex != wantEx) SetWindowLongPtrW(w, GWL_EXSTYLE, wantEx);
    if (style == want && GetWindowRect(w, &r) && EqualRect(&r, &mi.rcMonitor)) return TRUE;
    SetWindowPos(w, HWND_TOP, mi.rcMonitor.left, mi.rcMonitor.top, mi.rcMonitor.right - mi.rcMonitor.left,
                 mi.rcMonitor.bottom - mi.rcMonitor.top, SWP_FRAMECHANGED | SWP_NOOWNERZORDER);
    return GetWindowRect(w, &r) && EqualRect(&r, &mi.rcMonitor);
}

/** Borderless on / off: 1 = done, 0 = no game window or Windows refused. */
JNIEXPORT jboolean JNICALL Java_com_sunclient_util_WinNative_borderless(JNIEnv *env, jclass c, jboolean on) {
    if (on) {
        HWND w = NULL;
        EnumWindows(findGame, (LPARAM) &w);
        if (!w) return JNI_FALSE;
        gameWindow = w;
        oldStyle = GetWindowLongPtrW(w, GWL_STYLE);
        oldEx = GetWindowLongPtrW(w, GWL_EXSTYLE);
        oldPlace.length = sizeof oldPlace;
        GetWindowPlacement(w, &oldPlace);
        if (oldStyle & WS_MAXIMIZE) ShowWindow(w, SW_RESTORE);         // a maximised window ignores a new size
        return cover(w) ? JNI_TRUE : JNI_FALSE;
    }
    if (!gameWindow || !IsWindow(gameWindow)) return JNI_FALSE;
    SetWindowLongPtrW(gameWindow, GWL_STYLE, oldStyle & ~(LONG_PTR) WS_MAXIMIZE);
    SetWindowLongPtrW(gameWindow, GWL_EXSTYLE, oldEx);
    SetWindowPlacement(gameWindow, &oldPlace);
    SetWindowPos(gameWindow, NULL, 0, 0, 0, 0, SWP_FRAMECHANGED | SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOOWNERZORDER);
    gameWindow = NULL;
    return JNI_TRUE;
}

/** While borderless: puts the window back over the monitor after a resolution, scaling or monitor change. */
JNIEXPORT jboolean JNICALL Java_com_sunclient_util_WinNative_borderlessKeep(JNIEnv *env, jclass c) {
    if (!gameWindow || !IsWindow(gameWindow)) return JNI_FALSE;
    return IsIconic(gameWindow) || cover(gameWindow) ? JNI_TRUE : JNI_FALSE;
}

// ------------------------------------------------------------------ recording

#define MAX_SEGS 64
#define SEG_100NS 20000000LL                     // 2 s segments

typedef struct {
    WCHAR path[MAX_PATH];
    LONGLONG startNs;                            // capture time of its first frame
    unsigned serial;
    LONG done;                                   // finalized, safe to read (guarded by Rec.cs)
} Seg;

typedef struct {
    CRITICAL_SECTION cs;
    IMFSinkWriter *w;
    DWORD stream;
    int inW, inH, outW, outH, fps, kbps;
    LONGLONG firstNs;                            // first frame of the current file
    int haveFirst;
    int *xmap;
    // shadow rewind
    int segmented, keepSegs, segCount;
    WCHAR dir[MAX_PATH];
    unsigned segSerial;
    int saving;                                  // a clip is being saved: keep old segments
    Seg segs[MAX_SEGS];
} Rec;

static void com(void) {
    static volatile LONG started = 0;
    CoInitializeEx(NULL, COINIT_MULTITHREADED);
    if (InterlockedCompareExchange(&started, 1, 0) == 0) MFStartup(MF_VERSION, MFSTARTUP_FULL);
}

static WCHAR *jstr(JNIEnv *env, jstring s, WCHAR *out, int cap) {
    const jchar *p = (*env)->GetStringChars(env, s, NULL);
    jsize n = (*env)->GetStringLength(env, s);
    if (n >= cap) n = cap - 1;
    memcpy(out, p, n * sizeof(WCHAR));
    out[n] = 0;
    (*env)->ReleaseStringChars(env, s, p);
    return out;
}

static IMFSinkWriter *openWriter(Rec *r, const WCHAR *path, DWORD *stream) {
    IMFAttributes *a = NULL;
    IMFSinkWriter *w = NULL;
    IMFMediaType *out = NULL, *in = NULL;
    MFCreateAttributes(&a, 2);
    IMFAttributes_SetUINT32(a, &MF_READWRITE_ENABLE_HARDWARE_TRANSFORMS, TRUE);
    IMFAttributes_SetUINT32(a, &MF_SINK_WRITER_DISABLE_THROTTLING, TRUE);
    HRESULT hr = MFCreateSinkWriterFromURL(path, NULL, a, &w);
    IMFAttributes_Release(a);
    if (FAILED(hr)) return NULL;

    MFCreateMediaType(&out);
    IMFMediaType_SetGUID(out, &MF_MT_MAJOR_TYPE, &MFMediaType_Video);
    IMFMediaType_SetGUID(out, &MF_MT_SUBTYPE, &MFVideoFormat_H264);
    IMFMediaType_SetUINT32(out, &MF_MT_AVG_BITRATE, (UINT32) r->kbps * 1000);
    IMFMediaType_SetUINT32(out, &MF_MT_INTERLACE_MODE, MFVideoInterlace_Progressive);
    IMFMediaType_SetUINT64(out, &MF_MT_FRAME_SIZE, ((UINT64) r->outW << 32) | (UINT32) r->outH);
    IMFMediaType_SetUINT64(out, &MF_MT_FRAME_RATE, ((UINT64) r->fps << 32) | 1);
    IMFMediaType_SetUINT64(out, &MF_MT_PIXEL_ASPECT_RATIO, ((UINT64) 1 << 32) | 1);
    hr = IMFSinkWriter_AddStream(w, out, stream);
    IMFMediaType_Release(out);
    if (SUCCEEDED(hr)) {
        MFCreateMediaType(&in);
        IMFMediaType_SetGUID(in, &MF_MT_MAJOR_TYPE, &MFMediaType_Video);
        IMFMediaType_SetGUID(in, &MF_MT_SUBTYPE, &MFVideoFormat_RGB32);
        IMFMediaType_SetUINT32(in, &MF_MT_INTERLACE_MODE, MFVideoInterlace_Progressive);
        IMFMediaType_SetUINT64(in, &MF_MT_FRAME_SIZE, ((UINT64) r->outW << 32) | (UINT32) r->outH);
        IMFMediaType_SetUINT64(in, &MF_MT_FRAME_RATE, ((UINT64) r->fps << 32) | 1);
        IMFMediaType_SetUINT64(in, &MF_MT_PIXEL_ASPECT_RATIO, ((UINT64) 1 << 32) | 1);
        IMFMediaType_SetUINT32(in, &MF_MT_DEFAULT_STRIDE, (UINT32) (r->outW * 4));
        hr = IMFSinkWriter_SetInputMediaType(w, *stream, in, NULL);
        IMFMediaType_Release(in);
    }
    if (SUCCEEDED(hr)) hr = IMFSinkWriter_BeginWriting(w);
    if (FAILED(hr)) { IMFSinkWriter_Release(w); return NULL; }
    return w;
}

typedef struct { Rec *r; IMFSinkWriter *w; unsigned serial; } Finish;

static void markDone(Rec *r, unsigned serial) {
    EnterCriticalSection(&r->cs);
    for (int i = 0; i < r->segCount; i++) if (r->segs[i].serial == serial) r->segs[i].done = 1;
    LeaveCriticalSection(&r->cs);
}

static DWORD WINAPI finishThread(LPVOID p) {
    Finish *f = (Finish *) p;
    com();
    IMFSinkWriter_Finalize(f->w);
    IMFSinkWriter_Release(f->w);
    markDone(f->r, f->serial);
    free(f);
    return 0;
}

/** Finishes a segment on a background thread (Finalize flushes the encoder, which can take a while). Called with cs held. */
static void finishAsync(Rec *r, IMFSinkWriter *w, unsigned serial) {
    Finish *f = malloc(sizeof(Finish));
    f->r = r; f->w = w; f->serial = serial;
    HANDLE t = CreateThread(NULL, 0, finishThread, f, 0, NULL);
    if (t) CloseHandle(t);
    else {                                       // no thread: finish here (cs is re-entrant for this thread)
        IMFSinkWriter_Finalize(w); IMFSinkWriter_Release(w);
        for (int i = 0; i < r->segCount; i++) if (r->segs[i].serial == serial) r->segs[i].done = 1;
        free(f);
    }
}

/** True once every segment in [from, segCount) is finalized. Called with cs held. */
static int allDone(Rec *r, unsigned fromSerial) {
    for (int i = 0; i < r->segCount; i++) if (r->segs[i].serial >= fromSerial && !r->segs[i].done) return 0;
    return 1;
}

static int startSegment(Rec *r, LONGLONG nowNs) {
    if (r->segCount == MAX_SEGS) {                                   // drop the oldest entry
        DeleteFileW(r->segs[0].path);
        memmove(&r->segs[0], &r->segs[1], sizeof(Seg) * (MAX_SEGS - 1));
        r->segCount--;
    }
    Seg *s = &r->segs[r->segCount];
    _snwprintf(s->path, MAX_PATH, L"%ls\\seg-%u.mp4", r->dir, r->segSerial++);
    s->path[MAX_PATH - 1] = 0;
    s->startNs = nowNs;
    s->serial = r->segSerial - 1;
    s->done = 0;
    r->w = openWriter(r, s->path, &r->stream);
    if (!r->w) return 0;
    r->segCount++;
    r->firstNs = nowNs;
    r->haveFirst = 1;
    // forget segments older than what a clip can use
    while (!r->saving && r->segCount > r->keepSegs + 2 && r->segs[0].done) {
        DeleteFileW(r->segs[0].path);
        memmove(&r->segs[0], &r->segs[1], sizeof(Seg) * (r->segCount - 1));
        r->segCount--;
    }
    return 1;
}

JNIEXPORT jlong JNICALL Java_com_sunclient_util_WinNative_recOpen(JNIEnv *env, jclass c, jstring path, jboolean segmented,
        jint w, jint h, jint outW, jint outH, jint fps, jint kbps, jint keepSeconds) {
    com();
    Rec *r = calloc(1, sizeof(Rec));
    InitializeCriticalSection(&r->cs);
    r->inW = w; r->inH = h; r->outW = outW & ~1; r->outH = outH & ~1; r->fps = fps > 0 ? fps : 60; r->kbps = kbps > 0 ? kbps : 12000;
    r->xmap = malloc(sizeof(int) * r->outW);
    for (int x = 0; x < r->outW; x++) r->xmap[x] = (int) ((long long) x * w / r->outW);
    r->segmented = segmented;
    WCHAR p[MAX_PATH];
    jstr(env, path, p, MAX_PATH);
    if (segmented) {
        wcscpy(r->dir, p);
        CreateDirectoryW(r->dir, NULL);
        r->keepSegs = (keepSeconds + 1) / 2 + 1;
        return (jlong) (intptr_t) r;                                 // the first segment opens with the first frame
    }
    // make sure the folder exists
    WCHAR d[MAX_PATH];
    wcscpy(d, p);
    WCHAR *slash = wcsrchr(d, L'\\');
    if (!slash) slash = wcsrchr(d, L'/');
    if (slash) { *slash = 0; CreateDirectoryW(d, NULL); }
    r->w = openWriter(r, p, &r->stream);
    if (!r->w) { free(r->xmap); DeleteCriticalSection(&r->cs); free(r); return 0; }
    return (jlong) (intptr_t) r;
}

JNIEXPORT jboolean JNICALL Java_com_sunclient_util_WinNative_recFrame(JNIEnv *env, jclass c, jlong handle, jobject pixels, jint stride, jlong timeNs) {
    Rec *r = (Rec *) (intptr_t) handle;
    if (!r) return JNI_FALSE;
    unsigned char *src = (*env)->GetDirectBufferAddress(env, pixels);
    if (!src) return JNI_FALSE;
    com();
    EnterCriticalSection(&r->cs);
    jboolean ok = JNI_FALSE;
    if (r->segmented) {
        if (!r->w) startSegment(r, timeNs);
        else if ((timeNs - r->firstNs) / 100 >= SEG_100NS) {         // rotate: finish this segment in the background
            finishAsync(r, r->w, r->segs[r->segCount - 1].serial);
            r->w = NULL;
            startSegment(r, timeNs);
        }
    }
    if (r->w) {
        if (!r->haveFirst) { r->firstNs = timeNs; r->haveFirst = 1; }
        IMFMediaBuffer *buf = NULL;
        DWORD size = (DWORD) (r->outW * r->outH * 4);
        if (SUCCEEDED(MFCreateMemoryBuffer(size, &buf))) {
            BYTE *dst = NULL;
            if (SUCCEEDED(IMFMediaBuffer_Lock(buf, &dst, NULL, NULL))) {
                for (int y = 0; y < r->outH; y++) {
                    int sy = r->inH - 1 - (int) ((long long) y * r->inH / r->outH);   // GL rows are bottom-up
                    const unsigned int *srow = (const unsigned int *) (src + (size_t) sy * stride);
                    unsigned int *drow = (unsigned int *) (dst + (size_t) y * r->outW * 4);
                    if (r->outW == r->inW) memcpy(drow, srow, (size_t) r->outW * 4);
                    else for (int x = 0; x < r->outW; x++) drow[x] = srow[r->xmap[x]];
                }
                IMFMediaBuffer_Unlock(buf);
                IMFMediaBuffer_SetCurrentLength(buf, size);
                IMFSample *sample = NULL;
                if (SUCCEEDED(MFCreateSample(&sample))) {
                    IMFSample_AddBuffer(sample, buf);
                    IMFSample_SetSampleTime(sample, (timeNs - r->firstNs) / 100);
                    IMFSample_SetSampleDuration(sample, 10000000LL / r->fps);
                    ok = SUCCEEDED(IMFSinkWriter_WriteSample(r->w, r->stream, sample)) ? JNI_TRUE : JNI_FALSE;
                    IMFSample_Release(sample);
                }
            }
            IMFMediaBuffer_Release(buf);
        }
    }
    LeaveCriticalSection(&r->cs);
    return ok;
}

/** Copies every sample of the segments [from, to) into one file, shifting timestamps so they follow on. */
static int remux(Seg *list, int n, const WCHAR *out) {
    IMFSinkWriter *w = NULL;
    DWORD stream = 0;
    int started = 0, wrote = 0;
    LONGLONG offset = 0;
    for (int i = 0; i < n; i++) {
        IMFSourceReader *rd = NULL;
        if (FAILED(MFCreateSourceReaderFromURL(list[i].path, NULL, &rd))) continue;
        IMFSourceReader_SetStreamSelection(rd, (DWORD) MF_SOURCE_READER_ALL_STREAMS, FALSE);
        IMFSourceReader_SetStreamSelection(rd, (DWORD) MF_SOURCE_READER_FIRST_VIDEO_STREAM, TRUE);
        if (!started) {
            IMFMediaType *t = NULL;
            if (FAILED(IMFSourceReader_GetNativeMediaType(rd, (DWORD) MF_SOURCE_READER_FIRST_VIDEO_STREAM, 0, &t))) { IMFSourceReader_Release(rd); continue; }
            if (FAILED(MFCreateSinkWriterFromURL(out, NULL, NULL, &w))) { IMFMediaType_Release(t); IMFSourceReader_Release(rd); return 0; }
            HRESULT hr = IMFSinkWriter_AddStream(w, t, &stream);
            if (SUCCEEDED(hr)) hr = IMFSinkWriter_SetInputMediaType(w, stream, t, NULL);   // same type in and out: no encoder
            if (SUCCEEDED(hr)) hr = IMFSinkWriter_BeginWriting(w);
            IMFMediaType_Release(t);
            if (FAILED(hr)) { IMFSinkWriter_Release(w); IMFSourceReader_Release(rd); return 0; }
            started = 1;
        }
        LONGLONG first = -1, last = 0, dur = 0;
        for (;;) {
            DWORD idx = 0, flags = 0;
            LONGLONG ts = 0;
            IMFSample *s = NULL;
            if (FAILED(IMFSourceReader_ReadSample(rd, (DWORD) MF_SOURCE_READER_FIRST_VIDEO_STREAM, 0, &idx, &flags, &ts, &s))) break;
            if (s) {
                if (first < 0) first = ts;
                LONGLONG d = 0;
                IMFSample_GetSampleDuration(s, &d);
                if (d > 0) dur = d;
                last = ts;
                IMFSample_SetSampleTime(s, ts - first + offset);
                if (SUCCEEDED(IMFSinkWriter_WriteSample(w, stream, s))) wrote++;
                IMFSample_Release(s);
            }
            if (flags & MF_SOURCE_READERF_ENDOFSTREAM) break;
        }
        if (first >= 0) offset += last - first + (dur > 0 ? dur : 166666);
        IMFSourceReader_Release(rd);
    }
    if (!w) return 0;
    HRESULT hr = IMFSinkWriter_Finalize(w);
    IMFSinkWriter_Release(w);
    return SUCCEEDED(hr) && wrote > 0;
}

JNIEXPORT jboolean JNICALL Java_com_sunclient_util_WinNative_recSaveLast(JNIEnv *env, jclass c, jlong handle, jstring outPath, jint seconds) {
    Rec *r = (Rec *) (intptr_t) handle;
    if (!r || !r->segmented) return JNI_FALSE;
    com();
    WCHAR out[MAX_PATH];
    jstr(env, outPath, out, MAX_PATH);
    EnterCriticalSection(&r->cs);
    r->saving = 1;
    // close the segment being written so the clip reaches right up to now
    if (r->w && r->segCount > 0) {
        finishAsync(r, r->w, r->segs[r->segCount - 1].serial);
        r->w = NULL;
    }
    int n = 0, from = 0;
    if (r->segCount > 0) {
        LONGLONG cutoff = r->segs[r->segCount - 1].startNs - (LONGLONG) (seconds - 2) * 1000000000LL;
        while (from < r->segCount - 1 && r->segs[from + 1].startNs <= cutoff) from++;   // keep the one that straddles the cut
        n = r->segCount - from;
    }
    Seg *copy = malloc(sizeof(Seg) * (n > 0 ? n : 1));
    if (n > 0) memcpy(copy, &r->segs[from], sizeof(Seg) * n);
    unsigned firstSerial = n > 0 ? copy[0].serial : 0;
    LeaveCriticalSection(&r->cs);
    for (int t = 0; t < 500 && n > 0; t++) {                          // wait for the background finishes
        EnterCriticalSection(&r->cs);
        int done = allDone(r, firstSerial);
        LeaveCriticalSection(&r->cs);
        if (done) break;
        Sleep(10);
    }
    WCHAR d[MAX_PATH];
    wcscpy(d, out);
    WCHAR *slash = wcsrchr(d, L'\\');
    if (!slash) slash = wcsrchr(d, L'/');
    if (slash) { *slash = 0; CreateDirectoryW(d, NULL); }
    int ok = n > 0 && remux(copy, n, out);
    free(copy);
    EnterCriticalSection(&r->cs);
    r->saving = 0;
    LeaveCriticalSection(&r->cs);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_com_sunclient_util_WinNative_recClose(JNIEnv *env, jclass c, jlong handle) {
    Rec *r = (Rec *) (intptr_t) handle;
    if (!r) return;
    com();
    EnterCriticalSection(&r->cs);
    if (r->w) {
        IMFSinkWriter_Finalize(r->w); IMFSinkWriter_Release(r->w); r->w = NULL;
        if (r->segmented && r->segCount > 0) r->segs[r->segCount - 1].done = 1;
    }
    LeaveCriticalSection(&r->cs);
    if (r->segmented) {
        for (int t = 0; t < 500; t++) {                              // background finishes must end before freeing
            EnterCriticalSection(&r->cs);
            int done = allDone(r, 0);
            LeaveCriticalSection(&r->cs);
            if (done) break;
            Sleep(10);
        }
        for (int i = 0; i < r->segCount; i++) DeleteFileW(r->segs[i].path);
        RemoveDirectoryW(r->dir);
    }
    DeleteCriticalSection(&r->cs);
    free(r->xmap);
    free(r);
}

// ------------------------------------------------------------------ the music's sound (Skybeat moves to the beat)
//
// Windows 10 2004+: what the computer plays, without the game's own sounds. Mixed to mono into a short ring in memory
// and thrown away once the beat was measured. Never the microphone.
#include <initguid.h>
#include <mmdeviceapi.h>
#include <audioclient.h>
#include <propidl.h>

typedef struct { int type; struct { DWORD pid; int mode; } loop; } EarParams;    // AUDIOCLIENT_ACTIVATION_PARAMS
typedef HRESULT (WINAPI *ActivateFn)(LPCWSTR, REFIID, PROPVARIANT *, IActivateAudioInterfaceCompletionHandler *, IActivateAudioInterfaceAsyncOperation **);

#define EAR_RING 32768
#define EAR_RATE 44100
static float earRing[EAR_RING];
static volatile LONG64 earWrote;
static LONG64 earAt;
static HANDLE earThread, earStopped;
static volatile LONG earState;                     // 0 = starting, 1 = listening, below = an error

static HANDLE earReady;
static HRESULT STDMETHODCALLTYPE hQuery(IActivateAudioInterfaceCompletionHandler *t, REFIID id, void **out) {
    static const GUID agile = {0x94ea2b94, 0xe9cc, 0x49e0, {0xc0, 0xff, 0xee, 0x64, 0xca, 0x8f, 0x5b, 0x90}};
    static const GUID unknown = {0, 0, 0, {0xc0, 0, 0, 0, 0, 0, 0, 0x46}};
    if (IsEqualGUID(id, &unknown) || IsEqualGUID(id, &agile) || IsEqualGUID(id, &IID_IActivateAudioInterfaceCompletionHandler)) { *out = t; return S_OK; }
    *out = NULL;
    return E_NOINTERFACE;
}
static ULONG STDMETHODCALLTYPE hRef(IActivateAudioInterfaceCompletionHandler *t) { return 1; }      // lives as long as the DLL
static HRESULT STDMETHODCALLTYPE hDone(IActivateAudioInterfaceCompletionHandler *t, IActivateAudioInterfaceAsyncOperation *op) { SetEvent(earReady); return S_OK; }
static IActivateAudioInterfaceCompletionHandlerVtbl hTable = {hQuery, hRef, hRef, hDone};
static IActivateAudioInterfaceCompletionHandler earHandler = {&hTable};

static DWORD WINAPI earRun(LPVOID x) {
    IActivateAudioInterfaceAsyncOperation *op = NULL;
    IAudioClient *client = NULL;
    IAudioCaptureClient *cap = NULL;
    HANDLE tick = NULL;
    LONG bad = -1;
    CoInitializeEx(NULL, COINIT_MULTITHREADED);
    HMODULE lib = LoadLibraryW(L"mmdevapi.dll");
    ActivateFn activate = lib ? (ActivateFn) GetProcAddress(lib, "ActivateAudioInterfaceAsync") : NULL;
    if (!activate) goto end;
    EarParams p = {1, {GetCurrentProcessId(), 1}};                      // loopback of everything except this process and its children
    PROPVARIANT v;
    ZeroMemory(&v, sizeof(v));
    v.vt = VT_BLOB;
    v.blob.cbSize = sizeof(p);
    v.blob.pBlobData = (BYTE *) &p;
    bad = -2;
    if (FAILED(activate(L"VAD\\Process_Loopback", &IID_IAudioClient, &v, &earHandler, &op)) || WaitForSingleObject(earReady, 5000)) goto end;
    HRESULT r = E_FAIL;
    if (FAILED(IActivateAudioInterfaceAsyncOperation_GetActivateResult(op, &r, (IUnknown **) &client)) || FAILED(r) || !client) goto end;
    WAVEFORMATEX f = {WAVE_FORMAT_PCM, 2, EAR_RATE, EAR_RATE * 4, 4, 16, 0};
    bad = -3;
    if (FAILED(IAudioClient_Initialize(client, AUDCLNT_SHAREMODE_SHARED, AUDCLNT_STREAMFLAGS_LOOPBACK | AUDCLNT_STREAMFLAGS_EVENTCALLBACK, 200000, 0, &f, NULL))) goto end;
    tick = CreateEventW(NULL, FALSE, FALSE, NULL);
    if (FAILED(IAudioClient_SetEventHandle(client, tick)) || FAILED(IAudioClient_GetService(client, &IID_IAudioCaptureClient, (void **) &cap)) || FAILED(IAudioClient_Start(client))) goto end;
    bad = 1;
    earState = 1;
    HANDLE both[2] = {earStopped, tick};
    while (WaitForMultipleObjects(2, both, FALSE, 200) != WAIT_OBJECT_0) {
        UINT32 n = 0;
        while (SUCCEEDED(IAudioCaptureClient_GetNextPacketSize(cap, &n)) && n > 0) {
            BYTE *d;
            DWORD flags;
            if (FAILED(IAudioCaptureClient_GetBuffer(cap, &d, &n, &flags, NULL, NULL))) break;
            const short *s = (const short *) d;
            LONG64 w = earWrote;
            for (UINT32 i = 0; i < n; i++) earRing[(w + i) % EAR_RING] = (flags & AUDCLNT_BUFFERFLAGS_SILENT) ? 0 : (s[i * 2] + s[i * 2 + 1]) / 65536.0f;
            InterlockedExchange64(&earWrote, w + n);
            IAudioCaptureClient_ReleaseBuffer(cap, n);
        }
    }
    IAudioClient_Stop(client);
end:
    if (bad < 0) earState = bad;
    if (cap) IAudioCaptureClient_Release(cap);
    if (client) IAudioClient_Release(client);
    if (op) IActivateAudioInterfaceAsyncOperation_Release(op);
    if (tick) CloseHandle(tick);
    CoUninitialize();
    return 0;
}

static void earStop(void) {
    if (!earThread) return;
    SetEvent(earStopped);
    WaitForSingleObject(earThread, 6000);
    CloseHandle(earThread);
    CloseHandle(earStopped);
    CloseHandle(earReady);
    earThread = NULL;
}

/** 1 = listening, below 0 = this Windows can't. */
JNIEXPORT jint JNICALL Java_com_sunclient_util_WinNative_earOpen(JNIEnv *env, jclass c) {
    earStop();
    earState = 0;
    earAt = earWrote;
    earStopped = CreateEventW(NULL, TRUE, FALSE, NULL);
    earReady = CreateEventW(NULL, TRUE, FALSE, NULL);
    earThread = CreateThread(NULL, 0, earRun, NULL, 0, NULL);
    for (int i = 0; i < 300 && !earState; i++) Sleep(20);
    jint s = earState ? earState : -4;
    if (s < 0) earStop();
    return s;
}

JNIEXPORT jint JNICALL Java_com_sunclient_util_WinNative_earRate(JNIEnv *env, jclass c) { return EAR_RATE; }

JNIEXPORT jint JNICALL Java_com_sunclient_util_WinNative_earRead(JNIEnv *env, jclass c, jfloatArray into) {
    LONG64 w = InterlockedCompareExchange64(&earWrote, 0, 0);
    jsize max = (*env)->GetArrayLength(env, into);
    if (w - earAt > max) earAt = w - max;
    jsize n = (jsize) (w - earAt), first = (jsize) (EAR_RING - earAt % EAR_RING);
    if (first > n) first = n;
    if (first > 0) (*env)->SetFloatArrayRegion(env, into, 0, first, earRing + earAt % EAR_RING);
    if (n > first) (*env)->SetFloatArrayRegion(env, into, first, n - first, earRing);
    earAt = w;
    return n;
}

JNIEXPORT void JNICALL Java_com_sunclient_util_WinNative_earClose(JNIEnv *env, jclass c) { earStop(); }

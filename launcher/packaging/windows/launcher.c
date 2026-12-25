/*
 * Sun Client.exe: starts the launcher's Java (runtime\bin\server\jvm.dll) inside this process, so Windows shows
 * "Sun Client" in the taskbar, Task Manager and pinned shortcuts instead of javaw.exe.
 *
 * Layout next to the exe:  app\sun-client-launcher.jar   runtime\ (a jlinked Java 21)
 * Built by build.sh with mingw-w64 (x86_64-w64-mingw32-gcc). jni.h comes from the Windows JDK.
 */
#ifndef UNICODE
#define UNICODE
#endif
#ifndef _UNICODE
#define _UNICODE
#endif
#include <windows.h>
#include <shellapi.h>
#include <shlobj.h>
#include <propsys.h>
#include <stdio.h>
#include <stdlib.h>
#include <wchar.h>
#include <jni.h>

typedef jint (JNICALL *CreateJavaVM_t)(JavaVM **, void **, void *);
typedef HRESULT (WINAPI *SetAumid_t)(PCWSTR);

static void fail(const wchar_t *msg) {
    MessageBoxW(NULL, msg, L"Sun Client", MB_ICONERROR | MB_OK);
    ExitProcess(1);
}

/* JVM option strings are read in the ANSI code page (UTF-8 with this exe's manifest on Windows 10 1903+). */
static char *ansi(const wchar_t *w) {
    int n = WideCharToMultiByte(CP_ACP, 0, w, -1, NULL, 0, NULL, NULL);
    char *s = (char *) malloc(n > 0 ? n : 1);
    if (n <= 0) { s[0] = 0; return s; }
    WideCharToMultiByte(CP_ACP, 0, w, -1, s, n, NULL, NULL);
    return s;
}

static void showException(JNIEnv *env, const wchar_t *what) {
    jthrowable t = (*env)->ExceptionOccurred(env);
    (*env)->ExceptionClear(env);
    wchar_t msg[2048];
    _snwprintf(msg, 2047, L"%ls", what);
    msg[2047] = 0;
    if (t) {
        jclass c = (*env)->FindClass(env, "java/lang/Object");
        jmethodID ts = c ? (*env)->GetMethodID(env, c, "toString", "()Ljava/lang/String;") : NULL;
        jstring s = ts ? (jstring) (*env)->CallObjectMethod(env, t, ts) : NULL;
        if (s) {
            const jchar *chars = (*env)->GetStringChars(env, s, NULL);
            jsize len = (*env)->GetStringLength(env, s);
            size_t at = wcslen(msg);
            _snwprintf(msg + at, 2047 - at, L"\n\n%.*ls", (int) (len > 1500 ? 1500 : len), (const wchar_t *) chars);
            msg[2047] = 0;
            (*env)->ReleaseStringChars(env, s, chars);
        }
        (*env)->ExceptionClear(env);
    }
    fail(msg);
}

/*
 * Shortcuts for the launcher (Shortcuts.java): "Sun Client.exe" --link / --unlink makes or removes a .lnk and quits,
 * without starting Java. What it needs comes in environment variables, so names need no quoting:
 * SUN_WHERE Desktop | Programs, SUN_NAME, SUN_ARGS, SUN_ICON (an .ico or this exe).
 */
static wchar_t *env_(const wchar_t *name) {
    static wchar_t none[1];
    DWORD n = GetEnvironmentVariableW(name, NULL, 0);
    if (!n) return none;
    wchar_t *v = (wchar_t *) calloc(n + 1, sizeof(wchar_t));
    GetEnvironmentVariableW(name, v, n + 1);
    return v;
}

/* Is this .lnk one of ours for the same thing? Then it is replaced. */
static BOOL ours(const wchar_t *lnk, const wchar_t *args) {
    IShellLinkW *l = NULL; IPersistFile *f = NULL;
    wchar_t to[MAX_PATH] = L"", with[2048] = L"";
    if (FAILED(CoCreateInstance(&CLSID_ShellLink, NULL, CLSCTX_INPROC_SERVER, &IID_IShellLinkW, (void **) &l))) return FALSE;
    if (SUCCEEDED(l->lpVtbl->QueryInterface(l, &IID_IPersistFile, (void **) &f))) {
        if (SUCCEEDED(f->lpVtbl->Load(f, lnk, STGM_READ))) {
            l->lpVtbl->GetPath(l, to, MAX_PATH, NULL, SLGP_RAWPATH);
            l->lpVtbl->GetArguments(l, with, 2048);
        }
        f->lpVtbl->Release(f);
    }
    l->lpVtbl->Release(l);
    const wchar_t *leaf = wcsrchr(to, L'\\');
    return leaf && !_wcsicmp(leaf + 1, L"Sun Client.exe") && !wcscmp(with, args);
}

static int shortcut(const wchar_t *exe, BOOL add) {
    HRESULT hr = CoInitializeEx(NULL, COINIT_APARTMENTTHREADED);
    if (FAILED(hr)) return hr;
    wchar_t *name = env_(L"SUN_NAME"), *args = env_(L"SUN_ARGS"), *icon = env_(L"SUN_ICON"), *dir = NULL;
    BOOL desktop = !_wcsicmp(env_(L"SUN_WHERE"), L"Desktop");
    hr = SHGetKnownFolderPath(desktop ? &FOLDERID_Desktop : &FOLDERID_Programs, KF_FLAG_CREATE, NULL, &dir);
    if (FAILED(hr)) return hr;
    size_t max = wcslen(dir) + wcslen(name) + 32;
    wchar_t *lnk = (wchar_t *) calloc(max, sizeof(wchar_t));
    _snwprintf(lnk, max - 1, L"%ls\\%ls.lnk", dir, name);
    if (!add) {
        if (GetFileAttributesW(lnk) == INVALID_FILE_ATTRIBUTES || !ours(lnk, args)) return 0;
        return DeleteFileW(lnk) ? 0 : (int) GetLastError();
    }
    for (int n = 2; GetFileAttributesW(lnk) != INVALID_FILE_ATTRIBUTES && !ours(lnk, args) && n < 100; n++)
        _snwprintf(lnk, max - 1, L"%ls\\%ls %d.lnk", dir, name, n);
    IShellLinkW *l = NULL; IPersistFile *f = NULL; IPropertyStore *p = NULL;
    hr = CoCreateInstance(&CLSID_ShellLink, NULL, CLSCTX_INPROC_SERVER, &IID_IShellLinkW, (void **) &l);
    if (FAILED(hr)) return hr;
    wchar_t work[MAX_PATH];
    wcscpy(work, exe);
    wchar_t *slash = wcsrchr(work, L'\\');
    if (slash) *slash = 0;
    l->lpVtbl->SetPath(l, exe);
    l->lpVtbl->SetArguments(l, args);
    l->lpVtbl->SetWorkingDirectory(l, work);
    l->lpVtbl->SetDescription(l, L"Sun Client");
    l->lpVtbl->SetIconLocation(l, *icon ? icon : exe, 0);
    if (!*args && SUCCEEDED(l->lpVtbl->QueryInterface(l, &IID_IPropertyStore, (void **) &p))) {     /* same taskbar identity as the window */
        static const PROPERTYKEY aumid = {{0x9F4C2855, 0x9F79, 0x4B39, {0xA8, 0xD0, 0xE1, 0xD4, 0x2D, 0xE1, 0xD5, 0xF3}}, 5};
        PROPVARIANT v;
        memset(&v, 0, sizeof v);
        v.vt = VT_LPWSTR;
        v.pwszVal = L"SunClient.Launcher";
        if (SUCCEEDED(p->lpVtbl->SetValue(p, &aumid, &v))) p->lpVtbl->Commit(p);
        p->lpVtbl->Release(p);
    }
    hr = l->lpVtbl->QueryInterface(l, &IID_IPersistFile, (void **) &f);
    if (SUCCEEDED(hr)) { hr = f->lpVtbl->Save(f, lnk, TRUE); f->lpVtbl->Release(f); }
    l->lpVtbl->Release(l);
    if (SUCCEEDED(hr)) SHChangeNotify(SHCNE_ASSOCCHANGED, SHCNF_IDLIST, NULL, NULL);                    /* show a changed icon now */
    return FAILED(hr) ? (int) hr : 0;
}

int WINAPI wWinMain(HINSTANCE inst, HINSTANCE prev, PWSTR cmdLine, int show) {
    (void) inst; (void) prev; (void) cmdLine; (void) show;

    /* Taskbar identity shared with the installer's shortcuts (so pinning and grouping work) */
    HMODULE shell = LoadLibraryW(L"shell32.dll");
    SetAumid_t setAumid = shell ? (SetAumid_t) GetProcAddress(shell, "SetCurrentProcessExplicitAppUserModelID") : NULL;
    if (setAumid) setAumid(L"SunClient.Launcher");

    wchar_t exe[MAX_PATH], dir[MAX_PATH], path[MAX_PATH * 2];
    DWORD n = GetModuleFileNameW(NULL, exe, MAX_PATH);
    if (n == 0 || n >= MAX_PATH) fail(L"Sun Client is installed in a folder with a path that is too long.");
    wcscpy(dir, exe);
    wchar_t *slash = wcsrchr(dir, L'\\');
    if (slash) *slash = 0;

    if (__argc == 2 && !wcscmp(__wargv[1], L"--link")) return shortcut(exe, TRUE);
    if (__argc == 2 && !wcscmp(__wargv[1], L"--unlink")) return shortcut(exe, FALSE);

    wchar_t bin[MAX_PATH * 2], jvm[MAX_PATH * 2], jar[MAX_PATH * 2];
    _snwprintf(bin, MAX_PATH * 2, L"%ls\\runtime\\bin", dir);
    _snwprintf(jvm, MAX_PATH * 2, L"%ls\\runtime\\bin\\server\\jvm.dll", dir);
    _snwprintf(jar, MAX_PATH * 2, L"%ls\\app\\sun-client-launcher.jar", dir);
    if (GetFileAttributesW(jvm) == INVALID_FILE_ATTRIBUTES || GetFileAttributesW(jar) == INVALID_FILE_ATTRIBUTES)
        fail(L"Sun Client's files are incomplete (runtime or app folder missing). Please reinstall Sun Client.");

    /* jvm.dll and the JDK's own DLLs need the C runtime that sits in runtime\bin */
    SetDllDirectoryW(bin);
    const wchar_t *pre[] = {L"vcruntime140.dll", L"vcruntime140_1.dll", L"msvcp140.dll"};
    for (int i = 0; i < 3; i++) {
        _snwprintf(path, MAX_PATH * 2, L"%ls\\%ls", bin, pre[i]);
        if (GetFileAttributesW(path) != INVALID_FILE_ATTRIBUTES) LoadLibraryW(path);
    }
    HMODULE lib = LoadLibraryW(jvm);
    if (!lib) fail(L"Couldn't load Sun Client's Java runtime (jvm.dll). Please reinstall Sun Client.");
    CreateJavaVM_t create = (CreateJavaVM_t) GetProcAddress(lib, "JNI_CreateJavaVM");
    if (!create) fail(L"Sun Client's Java runtime is damaged. Please reinstall Sun Client.");

    wchar_t cp[MAX_PATH * 3], exeProp[MAX_PATH * 2];
    _snwprintf(cp, MAX_PATH * 3, L"-Djava.class.path=%ls", jar);
    _snwprintf(exeProp, MAX_PATH * 2, L"-Dsun.launcher.exe=%ls", exe);
    JavaVMOption opts[] = {
        {ansi(cp), NULL},
        {ansi(exeProp), NULL},
        {"-Dsun.java.launcher=SUN_STANDARD", NULL},
        {"-Dsun.java.command=com.sunclient.launcher.Main", NULL},
        {"-Xss2m", NULL},
        {"-XX:+UseSerialGC", NULL},          /* a small, quick-starting heap for a UI */
        {"-Xmx768m", NULL},
        {"-Dstdout.encoding=UTF-8", NULL},
        {"-Dstderr.encoding=UTF-8", NULL},
    };
    JavaVMInitArgs args;
    args.version = JNI_VERSION_1_8;
    args.nOptions = sizeof(opts) / sizeof(opts[0]);
    args.options = opts;
    args.ignoreUnrecognized = JNI_TRUE;

    JavaVM *vm;
    JNIEnv *env;
    if (create(&vm, (void **) &env, &args) != JNI_OK) fail(L"Couldn't start Sun Client's Java runtime.");

    jclass mainClass = (*env)->FindClass(env, "com/sunclient/launcher/Main");
    if (!mainClass) showException(env, L"Sun Client's launcher is missing from app\\sun-client-launcher.jar.");
    jmethodID mainMethod = (*env)->GetStaticMethodID(env, mainClass, "main", "([Ljava/lang/String;)V");
    if (!mainMethod) showException(env, L"Sun Client's launcher has no main method.");

    /* arguments as UTF-16 straight into Java strings (no code page in between) */
    int argc = 0;
    wchar_t **argv = CommandLineToArgvW(GetCommandLineW(), &argc);
    jclass stringClass = (*env)->FindClass(env, "java/lang/String");
    jobjectArray jargs = (*env)->NewObjectArray(env, argc > 1 ? argc - 1 : 0, stringClass, NULL);
    for (int i = 1; i < argc; i++) {
        jstring s = (*env)->NewString(env, (const jchar *) argv[i], (jsize) wcslen(argv[i]));
        (*env)->SetObjectArrayElement(env, jargs, i - 1, s);
    }
    if (argv) LocalFree(argv);

    (*env)->CallStaticVoidMethod(env, mainClass, mainMethod, jargs);
    if ((*env)->ExceptionCheck(env)) showException(env, L"Sun Client stopped with an error.");

    /* keeps running until the window closes (the Swing threads are non-daemon) */
    (*vm)->DetachCurrentThread(vm);
    (*vm)->DestroyJavaVM(vm);
    return 0;
}

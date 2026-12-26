// Adds "Check for Updates…" to the Sun Client menu (under About) and calls MacMenu.clicked() on the Java side.
#import <Cocoa/Cocoa.h>
#include <jni.h>

static JavaVM *vm;
static jclass owner;

@interface SunMenuTarget : NSObject
- (void)check:(id)sender;
@end

@implementation SunMenuTarget
- (void)check:(id)sender {
    JNIEnv *env;
    BOOL attached = NO;
    if ((*vm)->GetEnv(vm, (void **) &env, JNI_VERSION_1_8) != JNI_OK) {
        if ((*vm)->AttachCurrentThreadAsDaemon(vm, (void **) &env, NULL) != JNI_OK) return;
        attached = YES;
    }
    jmethodID m = (*env)->GetStaticMethodID(env, owner, "clicked", "()V");
    if (m) (*env)->CallStaticVoidMethod(env, owner, m);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
}
@end

static SunMenuTarget *target;

static BOOL add(NSString *title) {
    NSMenu *main = [NSApp mainMenu];
    if (main == nil || [main numberOfItems] == 0) return NO;
    NSMenu *app = [[main itemAtIndex:0] submenu];
    if (app == nil) return NO;
    for (NSMenuItem *i in [app itemArray]) if ([i action] == @selector(check:)) return YES;      // already there
    if (target == nil) target = [[SunMenuTarget alloc] init];
    NSMenuItem *item = [[NSMenuItem alloc] initWithTitle:title action:@selector(check:) keyEquivalent:@""];
    [item setTarget:target];
    [app insertItem:item atIndex:MIN((NSInteger) 1, [app numberOfItems])];
    [item release];
    return YES;
}

JNIEXPORT void JNICALL Java_com_sunclient_launcher_MacMenu_install(JNIEnv *env, jclass c, jstring jtitle) {
    (*env)->GetJavaVM(env, &vm);
    if (owner == NULL) owner = (*env)->NewGlobalRef(env, c);
    const char *t = (*env)->GetStringUTFChars(env, jtitle, NULL);
    NSString *title = [[NSString alloc] initWithUTF8String:t];
    (*env)->ReleaseStringUTFChars(env, jtitle, t);
    // AppKit builds its menu on the main thread a little after the first window: try a few times
    for (int i = 0; i < 6; i++) {
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t) (i * 0.5 * NSEC_PER_SEC)), dispatch_get_main_queue(), ^{ add(title); });
    }
}

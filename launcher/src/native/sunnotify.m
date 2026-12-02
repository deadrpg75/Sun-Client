// macOS notifications for the Sun Client launcher, with actions (Accept / Reject / Snooze 5 min on party invites).
// Uses UserNotifications, which only works inside the app bundle (/Applications/Sun Client.app); a plain `java -jar`
// run has no bundle id, so init() returns false there and the launcher falls back to osascript notifications.
// Build: build.sh. Loaded by com.vortexclient.launcher.MacNotify.
#import <Foundation/Foundation.h>
#import <UserNotifications/UserNotifications.h>
#include <jni.h>

static JavaVM *jvm;
static jclass cb;
static jmethodID cbAction;

static void callJava(NSString *ident, NSString *action) {
    if (!jvm || !cb) return;
    JNIEnv *env = NULL;
    BOOL attached = NO;
    if ((*jvm)->GetEnv(jvm, (void **) &env, JNI_VERSION_1_6) != JNI_OK) {
        if ((*jvm)->AttachCurrentThreadAsDaemon(jvm, (void **) &env, NULL) != JNI_OK) return;
        attached = YES;
    }
    jstring a = (*env)->NewStringUTF(env, [ident UTF8String]);
    jstring b = (*env)->NewStringUTF(env, [action UTF8String]);
    (*env)->CallStaticVoidMethod(env, cb, cbAction, a, b);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    (*env)->DeleteLocalRef(env, a);
    (*env)->DeleteLocalRef(env, b);
    (void) attached;
}

@interface SunNotifyDelegate : NSObject <UNUserNotificationCenterDelegate>
@end

@implementation SunNotifyDelegate
- (void)userNotificationCenter:(UNUserNotificationCenter *)c willPresentNotification:(UNNotification *)n
         withCompletionHandler:(void (^)(UNNotificationPresentationOptions))done {
    done(UNNotificationPresentationOptionBanner | UNNotificationPresentationOptionList | UNNotificationPresentationOptionSound);
}

- (void)userNotificationCenter:(UNUserNotificationCenter *)c didReceiveNotificationResponse:(UNNotificationResponse *)r
         withCompletionHandler:(void (^)(void))done {
    NSString *action = r.actionIdentifier;
    if ([action isEqualToString:UNNotificationDefaultActionIdentifier]) action = @"open";
    else if ([action isEqualToString:UNNotificationDismissActionIdentifier]) action = @"dismiss";
    callJava(r.notification.request.identifier, action);
    done();
}
@end

static SunNotifyDelegate *delegate;
static BOOL ready;

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) { jvm = vm; return JNI_VERSION_1_6; }

JNIEXPORT jboolean JNICALL Java_com_vortexclient_launcher_MacNotify_init(JNIEnv *env, jclass cls) {
    if (ready) return JNI_TRUE;
    if (![[NSBundle mainBundle] bundleIdentifier]) return JNI_FALSE;     // not running as the .app
    cb = (*env)->NewGlobalRef(env, cls);
    cbAction = (*env)->GetStaticMethodID(env, cls, "onAction", "(Ljava/lang/String;Ljava/lang/String;)V");
    if (!cbAction) return JNI_FALSE;
    @autoreleasepool {
        UNUserNotificationCenter *c = [UNUserNotificationCenter currentNotificationCenter];
        delegate = [[SunNotifyDelegate alloc] init];
        c.delegate = delegate;
        UNNotificationAction *accept = [UNNotificationAction actionWithIdentifier:@"accept" title:@"Accept" options:UNNotificationActionOptionNone];
        UNNotificationAction *reject = [UNNotificationAction actionWithIdentifier:@"reject" title:@"Reject" options:UNNotificationActionOptionDestructive];
        UNNotificationAction *snooze = [UNNotificationAction actionWithIdentifier:@"snooze" title:@"Snooze this player for 5 min" options:UNNotificationActionOptionNone];
        UNNotificationCategory *invite = [UNNotificationCategory categoryWithIdentifier:@"SUN_INVITE" actions:@[accept, reject, snooze]
                                                                      intentIdentifiers:@[] options:UNNotificationCategoryOptionNone];
        [c setNotificationCategories:[NSSet setWithObject:invite]];
        [c requestAuthorizationWithOptions:(UNAuthorizationOptionAlert | UNAuthorizationOptionSound)
                         completionHandler:^(BOOL granted, NSError *error) {
            callJava(@"auth", granted ? @"granted" : @"denied");
        }];
    }
    ready = YES;
    return JNI_TRUE;
}

JNIEXPORT void JNICALL Java_com_vortexclient_launcher_MacNotify_post(JNIEnv *env, jclass cls, jstring jid, jstring jtitle, jstring jbody, jboolean invite) {
    if (!ready) return;
    const char *i = (*env)->GetStringUTFChars(env, jid, NULL), *t = (*env)->GetStringUTFChars(env, jtitle, NULL), *b = (*env)->GetStringUTFChars(env, jbody, NULL);
    @autoreleasepool {
        UNMutableNotificationContent *content = [[[UNMutableNotificationContent alloc] init] autorelease];
        content.title = [NSString stringWithUTF8String:t];
        content.body = [NSString stringWithUTF8String:b];
        content.sound = [UNNotificationSound defaultSound];
        if (invite) content.categoryIdentifier = @"SUN_INVITE";
        UNNotificationRequest *req = [UNNotificationRequest requestWithIdentifier:[NSString stringWithUTF8String:i] content:content trigger:nil];
        [[UNUserNotificationCenter currentNotificationCenter] addNotificationRequest:req withCompletionHandler:^(NSError *error) {
            if (error) callJava(@"error", [error localizedDescription]);
        }];
    }
    (*env)->ReleaseStringUTFChars(env, jid, i);
    (*env)->ReleaseStringUTFChars(env, jtitle, t);
    (*env)->ReleaseStringUTFChars(env, jbody, b);
}

JNIEXPORT void JNICALL Java_com_vortexclient_launcher_MacNotify_remove(JNIEnv *env, jclass cls, jstring jid) {
    if (!ready) return;
    const char *i = (*env)->GetStringUTFChars(env, jid, NULL);
    @autoreleasepool {
        NSString *s = [NSString stringWithUTF8String:i];
        [[UNUserNotificationCenter currentNotificationCenter] removeDeliveredNotificationsWithIdentifiers:@[s]];
    }
    (*env)->ReleaseStringUTFChars(env, jid, i);
}

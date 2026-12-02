package com.vortexclient.launcher;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * macOS notifications with actions (src/native/sunnotify.m). Party invites get Accept / Reject / Snooze this player
 * for 5 min in the notification's Options menu. Only works in the installed app (it needs the bundle id); elsewhere
 * {@link #available()} is false and the launcher uses plain osascript notifications.
 */
final class MacNotify {
    private MacNotify() {}

    interface Handler { void action(String id, String action); }

    static volatile Handler handler;
    private static Boolean ok;

    static synchronized boolean available() {
        if (ok != null) return ok;
        ok = false;
        try {
            if (!System.getProperty("os.name", "").toLowerCase().contains("mac")) return false;
            // UNUserNotificationCenter throws (and aborts the JVM) without an app bundle: plain `java -jar` must skip it
            if (!inAppBundle()) return false;
            InputStream in = MacNotify.class.getResourceAsStream("/natives/libsunnotify.dylib");
            if (in == null) return false;
            File f = File.createTempFile("sunnotify", ".dylib");
            f.deleteOnExit();
            OutputStream out = new FileOutputStream(f);
            try { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n); }
            finally { out.close(); in.close(); }
            System.load(f.getAbsolutePath());
            ok = init();
        } catch (Throwable t) { ok = false; }
        return ok;
    }

    private static boolean inAppBundle() {
        String app = System.getProperty("jpackage.app-path", "");
        return app.contains(".app/") || System.getProperty("java.home", "").contains(".app/Contents/");
    }

    private static native boolean init();

    static native void post(String id, String title, String body, boolean invite);

    static native void remove(String id);

    /** Called by the native side (on a macOS thread) when someone clicks a notification or one of its actions. */
    static void onAction(String id, String action) {
        Handler h = handler;
        if (h != null) h.action(id, action);
    }
}

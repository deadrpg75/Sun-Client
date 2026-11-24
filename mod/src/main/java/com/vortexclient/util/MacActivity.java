package com.vortexclient.util;

import com.sun.jna.Function;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.vortexclient.VortexClient;

/**
 * Tells macOS the game is doing latency-critical work, so App Nap and timer coalescing don't throttle it
 * (they cut the frame rate hard whenever the window isn't in front). Same as
 * [[NSProcessInfo processInfo] beginActivityWithOptions:... reason:@"..."], via JNA.
 */
public final class MacActivity {
    private static Pointer token;

    private MacActivity() {}

    public static void begin() {
        if (!MacFullscreen.isMac() || token != null) return;
        if (MacNative.ok()) {
            if (MacNative.beginActivity()) VortexClient.LOG.info("macOS App Nap disabled for the game");
            return;
        }
        try {
            NativeLibrary objc = NativeLibrary.getInstance("objc");
            Function msg = objc.getFunction("objc_msgSend");
            Function cls = objc.getFunction("objc_getClass"), sel = objc.getFunction("sel_registerName");
            Pointer info = (Pointer) msg.invoke(Pointer.class, new Object[]{cls.invoke(Pointer.class, new Object[]{"NSProcessInfo"}),
                    sel.invoke(Pointer.class, new Object[]{"processInfo"})});
            Pointer reason = (Pointer) msg.invoke(Pointer.class, new Object[]{cls.invoke(Pointer.class, new Object[]{"NSString"}),
                    sel.invoke(Pointer.class, new Object[]{"stringWithUTF8String:"}), "Playing Minecraft"});
            // NSActivityUserInitiated (0x00FFFFFF) | NSActivityLatencyCritical (0xFF00000000)
            long options = 0x00FFFFFFL | 0xFF00000000L;
            token = (Pointer) msg.invoke(Pointer.class, new Object[]{info, sel.invoke(Pointer.class, new Object[]{"beginActivityWithOptions:reason:"}), options, reason});
            if (token != null) msg.invoke(Pointer.class, new Object[]{token, sel.invoke(Pointer.class, new Object[]{"retain"})});
            VortexClient.LOG.info("macOS App Nap disabled for the game");
        } catch (Throwable t) {
            VortexClient.LOG.warn("Could not disable App Nap: {}", t.toString());
        }
    }
}

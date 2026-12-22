package com.sunclient.util;

/** Test only (-Dsun.hidden=true). */
public final class HiddenWindow {
    private HiddenWindow() {}

    /** A hidden test game never becomes the active app: it takes no keys and clicks from whoever is using the computer. */
    public static void stayInBackground() {
        if (!Boolean.getBoolean("sun.hidden")) return;
        if (!System.getProperty("os.name").startsWith("Mac")) return;
        try {
            long send = org.lwjgl.system.macosx.ObjCRuntime.getLibrary().getFunctionAddress("objc_msgSend");
            long app = org.lwjgl.system.JNI.invokePPP(org.lwjgl.system.macosx.ObjCRuntime.objc_getClass("NSApplication"),
                    org.lwjgl.system.macosx.ObjCRuntime.sel_getUid("sharedApplication"), send);
            org.lwjgl.system.JNI.invokePPPP(app, org.lwjgl.system.macosx.ObjCRuntime.sel_getUid("setActivationPolicy:"), 2L, send);   // prohibited
        } catch (Throwable t) { System.err.println("Test window stays activatable: " + t); }
    }
}

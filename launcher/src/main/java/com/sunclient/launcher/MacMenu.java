package com.sunclient.launcher;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** "Check for Updates…" in the Sun Client menu on a Mac, under About. */
final class MacMenu {
    private MacMenu() {}

    private static volatile Runnable action;

    static void install(Runnable onClick) {
        if (!Platform.isMac()) return;
        action = onClick;
        try {
            File f = File.createTempFile("sunmenu", ".dylib");
            f.deleteOnExit();
            try (InputStream in = MacMenu.class.getResourceAsStream("/natives/libsunmenu.dylib"); OutputStream out = new FileOutputStream(f)) {
                if (in == null) return;
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            }
            System.load(f.getAbsolutePath());
            install("Check for Updates\u2026");
        } catch (Throwable t) {
            System.err.println("No Check for Updates menu item: " + t);
        }
    }

    private static native void install(String title);

    /** From AppKit's main thread: the work goes to Swing's. */
    @SuppressWarnings("unused")
    private static void clicked() {
        final Runnable r = action;
        if (r != null) javax.swing.SwingUtilities.invokeLater(r);
    }
}

package com.sunclient.launcher;

import java.io.File;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.FutureTask;

/**
 * The slow parts of opening the window (fonts, pictures, the light / dark question), started side by side as the first
 * thing the launcher does. Whoever needs one takes it from here and waits only for what isn't finished. Everything
 * runs inside the launcher itself, once per start.
 */
final class Preload {
    private Preload() {}

    private static final Map<String, FutureTask<Object>> TASKS = new ConcurrentHashMap<String, FutureTask<Object>>();

    /** Starts {@code work} on its own thread; {@link #take} hands out what it made. */
    static void start(String name, Callable<Object> work) {
        FutureTask<Object> t = new FutureTask<Object>(work);
        TASKS.put(name, t);
        Thread th = new Thread(t, "Start: " + name);
        th.setDaemon(true);
        th.start();
    }

    /** What {@code name} made, once: null if it was never started, was taken already or failed. */
    @SuppressWarnings("unchecked")
    static <T> T take(String name) {
        FutureTask<Object> t = TASKS.remove(name);
        if (t == null) return null;
        try { return (T) t.get(); } catch (Exception e) { return null; }
    }

    /** Everything the first picture needs. */
    static void window(final Settings settings) {
        start("theme", () -> Ui.resolveTheme(settings.theme));
        start("window system", () -> {
            Anim.hiResTimer();                             // asks the screen for its refresh rate, which starts the window system
            java.awt.Toolkit.getDefaultToolkit();
            return null;
        });
        start("text", () -> { Ui.font(Ui.REGULAR, 12); return null; });
        start("titles", () -> { Ui.display(Ui.REGULAR, 12); return null; });
        for (final String f : new String[]{"base.jpg", "glow.png"}) start("home " + f, () -> HeroMotion.load(f));
        start("home video", () -> { HomeVideo.available(); return null; });
        final String own = settings.backgroundImage;
        if (own != null && !own.isEmpty()) start("background", () -> javax.imageio.ImageIO.read(new File(own)));
    }
}

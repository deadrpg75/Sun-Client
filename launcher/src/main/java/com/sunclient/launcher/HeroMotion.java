package com.sunclient.launcher;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * The animated Home background: Steve and a sheep on a clifftop, watching the sun set. Made by
 * tools/panorama/CliffSunset.java -Dlayers as a still base photo plus the parts that move: the sky band once a
 * second (crossfaded here, so the clouds drift), the sun's disc and halo (laid over the washes so it stays bright), the corner with Steve and the sheep as a 12 s idle loop plus the
 * gag every 24 s, and the light shafts around the sun (pulsed here). The sky repeats every {@code loop}
 * seconds.
 *
 * Pieces are prepared on a worker thread at device resolution, aligned to the backdrop layer's pixel grid and with
 * the same washes, so painting them is a 1:1 blit (and the sky crossfade happens on the GPU).
 */
final class HeroMotion {
    private static final String DIR = "/art/cliff/";

    final BufferedImage base;
    private final BufferedImage rays, glow;
    private final int loopMs, skyH, skyFrames, skyFps, sunX, sunY, raysX, raysY, raysPeriodMs, glowX, glowY, ax, ay, aw, ah, idleN, idleFps, evStartMs, evN, evFps, actorLoops;

    /** Paints the backdrop's washes in layer logical px (the same code the backdrop layer uses). */
    interface Washes { void paint(Graphics2D g, int lw, int lh, int w, boolean light); }

    /** Where the photo sits in the backdrop layer (logical px) and what a patch needs to match it. */
    static final class Geometry {
        final double ix, iy, is, ds;
        final int lw, lh, w;
        final boolean light;
        final String key;
        Geometry(double ix, double iy, double is, double ds, int lw, int lh, int w, boolean light, String key) {
            this.ix = ix; this.iy = iy; this.is = is; this.ds = ds; this.lw = lw; this.lh = lh; this.w = w; this.light = light; this.key = key;
        }
    }

    /** A finished piece: draw it at (dx, dy) device px from the backdrop layer's origin. */
    static final class Patch {
        final BufferedImage img;
        final int dx, dy;
        final String geo;
        Patch(BufferedImage img, int dx, int dy, String geo) { this.img = img; this.dx = dx; this.dy = dy; this.geo = geo; }
        /** The area it covers in layer logical px. */
        Rectangle logical(double ds) {
            return new Rectangle((int) Math.floor(dx / ds) - 1, (int) Math.floor(dy / ds) - 1, (int) Math.ceil(img.getWidth() / ds) + 3, (int) Math.ceil(img.getHeight() / ds) + 3);
        }
    }

    private final Washes washes;
    private final Runnable changed;
    private volatile Geometry geo;
    private final Map<String, Patch> ready = new LinkedHashMap<String, Patch>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Patch> e) { return size() > 12; }
    };
    private volatile boolean running = true, active, overlayOnly;

    private HeroMotion(Properties p, BufferedImage base, BufferedImage rays, BufferedImage glow, Washes washes, Runnable changed) {
        this.base = base;
        this.rays = rays;
        this.glow = glow;
        this.washes = washes;
        this.changed = changed;
        loopMs = i(p, "loop") * 1000;
        skyH = i(p, "sky.height");
        skyFrames = i(p, "sky.frames");
        skyFps = i(p, "sky.fps");
        sunX = i(p, "sun.x");
        sunY = i(p, "sun.y");
        raysX = i(p, "rays.x");
        raysY = i(p, "rays.y");
        raysPeriodMs = i(p, "rays.period") * 1000;
        glowX = Integer.parseInt(p.getProperty("glow.x", "0").trim());
        glowY = Integer.parseInt(p.getProperty("glow.y", "0").trim());
        ax = i(p, "actors.x"); ay = i(p, "actors.y"); aw = i(p, "actors.w"); ah = i(p, "actors.h");
        idleN = i(p, "idle.frames"); idleFps = i(p, "idle.fps");
        evStartMs = i(p, "event.start") * 1000; evN = i(p, "event.frames"); evFps = i(p, "event.fps");
        actorLoops = Math.max(1, Integer.parseInt(p.getProperty("actors.loops", "2").trim()));   // 2 x 12 s: the gag every 24 s
        Thread t = new Thread(this::work, "Home background");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    private static int i(Properties p, String k) { return Integer.parseInt(p.getProperty(k).trim()); }

    /** Null if the layers aren't bundled. {@code changed} runs (on any thread) when a new piece is ready. */
    static HeroMotion load(Washes washes, Runnable changed) {
        try (InputStream in = HeroMotion.class.getResourceAsStream(DIR + "meta.properties")) {
            if (in == null) return null;
            Properties p = new Properties();
            p.load(in);
            BufferedImage base = read("base.jpg"), rays = read("rays.png"), glow = read("glow.png");
            return base == null ? null : new HeroMotion(p, base, rays, glow, washes, changed);
        } catch (Exception e) {
            return null;
        }
    }

    private static BufferedImage read(String name) {
        BufferedImage made = Preload.take("home " + name);
        return made != null ? made : load(name);
    }

    static BufferedImage load(String name) {
        try (InputStream in = HeroMotion.class.getResourceAsStream(DIR + name)) {
            return in == null ? null : ImageIO.read(in);
        } catch (Exception e) {
            return null;
        }
    }

    /** The backdrop layer changed (size, theme, scale). */
    void geometry(Geometry g) { if (geo == null || !geo.key.equals(g.key)) { geo = g; synchronized (this) { notifyAll(); } } }

    /** Whether Home is visible and the window is in front; the worker sleeps otherwise. */
    void active(boolean on) { if (on != active) { active = on; if (on) synchronized (this) { notifyAll(); } } }

    /** While the video plays (macOS), only the sun's glow is needed from the layers. */
    void overlayOnly(boolean on) { overlayOnly = on; }

    void dispose() { running = false; synchronized (this) { notifyAll(); } }

    // ------------------------------------------------------------------ what shows when

    /** Test hook: -Dsun.motion.at=<seconds> starts the loops at that moment (e.g. 15 = just before the gag at 16 s). */
    private static final long SHIFT = System.getProperty("sun.motion.at") == null ? 0
            : (long) (Double.parseDouble(System.getProperty("sun.motion.at")) * 1000) - System.currentTimeMillis();

    private long phase(long now) { return Math.floorMod(now + SHIFT, (long) loopMs); }

    /**
     * Steve and the sheep run on their own cycle, shorter than the sky's: the idle loop, then the gag in its last
     * event.frames. The cycle is a whole number of idle loops (actors.loops in the meta, default 2 = 24 s), and the
     * idle pose picks up exactly where the gag leaves off and leads exactly into where it starts (both come from the
     * same timeline, where the gag began at idle phase event.start % idle length).
     */
    String actorId(long now) {
        long idleMs = idleN * 1000L / idleFps, evLen = evN * 1000L / evFps;
        long cycle = idleMs * actorLoops, t = Math.floorMod(now + SHIFT, cycle), evAt = cycle - evLen;
        if (t >= evAt) return String.format("e%03d", Math.min(evN - 1, (int) ((t - evAt) * evFps / 1000)));
        long idle = Math.floorMod(evStartMs % idleMs - evAt + t, idleMs);
        return String.format("i%03d", (int) (idle * idleFps / 1000) % idleN);
    }

    int skyIndex(long now) { return (int) (phase(now) * skyFps / 1000) % skyFrames; }

    /** How far into the crossfade to the next sky frame, in 1/8 steps (smooth enough for drifting clouds). */
    float skyMix(long now) {
        long per = 1000 / skyFps;
        return Math.round((phase(now) % per) / (float) per * 8) / 8f;
    }

    /** The light shafts pulse with the sun's glow (period from the meta) ... */
    float raysAlpha(long now) {
        double s = Math.sin(phase(now) * Math.PI * 2 / raysPeriodMs);
        return Math.round((0.6f + 0.4f * (float) s) * 30) / 30f;
    }

    /** ... and sway around the sun, a few degrees either way over about 20 s (a period that divides the loop), in 1/4 degree steps. */
    double raysAngle(long now) {
        double period = loopMs / (double) Math.max(1, Math.round(loopMs / 20000.0));
        double a = Math.toRadians(3.5) * Math.sin(phase(now) * Math.PI * 2 / period);
        return Math.round(a / Math.toRadians(0.25)) * Math.toRadians(0.25);
    }

    /** The sun's centre in backdrop-layer device px (what the shafts turn around). */
    double[] sunDevice() {
        Geometry g = geo;
        return g == null ? null : new double[]{(g.ix + g.is * sunX) * g.ds, (g.iy + g.is * sunY) * g.ds};
    }

    Patch actor(long now) { return get(actorId(now)); }
    Patch sky(int k) { return get(String.format("s%03d", k % skyFrames)); }
    Patch rays() { return get("rays"); }
    /** The sun and its halo, laid over the washes so the sun stays bright (static). */
    Patch glow() { return get("glow"); }

    private Patch get(String id) {
        Geometry g = geo;
        synchronized (ready) {
            Patch p = ready.get(id);
            return p != null && g != null && p.geo.equals(g.key) ? p : null;
        }
    }

    // ------------------------------------------------------------------ worker

    private void work() {
        while (running) {
            Geometry g = geo;
            if (g == null || !active) { pause(400); continue; }
            long now = System.currentTimeMillis();
            int k = skyIndex(now);
            int step = 1000 / (actorId(now).startsWith("e") ? evFps : idleFps);
            String[] want = overlayOnly ? new String[]{"glow"} : new String[]{actorId(now), actorId(now + step), actorId(now + 2 * step), "rays", "glow",
                    String.format("s%03d", k), String.format("s%03d", (k + 1) % skyFrames), String.format("s%03d", (k + 2) % skyFrames)};
            boolean made = false;
            for (String id : want) {
                synchronized (ready) { Patch p = ready.get(id); if (p != null && p.geo.equals(g.key)) continue; }
                Patch p = make(id, g);
                if (p == null) continue;
                synchronized (ready) { ready.put(id, p); }
                made = true;
                if (geo != g) break;
            }
            if (made) changed.run();
            else pause(overlayOnly ? 300 : 12);
        }
    }

    private synchronized void pause(long ms) { try { wait(ms); } catch (InterruptedException ignored) {} }

    private Patch make(String id, Geometry g) {
        if (id.equals("rays")) return rays == null ? null : patch(rays, raysX, raysY, g, true);
        if (id.equals("glow")) return glow == null ? null : patch(glow, glowX, glowY, g, true);
        if (id.startsWith("s")) {
            BufferedImage img = read("sky/" + id + ".jpg");
            return img == null ? null : patch(img, 0, 0, g, false);
        }
        BufferedImage img = read("actors/" + id + ".jpg");
        return img == null ? null : patch(img, ax, ay, g, false);
    }

    /**
     * Draws {@code img} (placed at sx, sy in photo px) exactly as the backdrop layer drew the photo, then the washes.
     * Edges inside the photo are inset 2 px so bilinear filtering never reaches past the piece.
     */
    private Patch patch(BufferedImage img, int sx, int sy, Geometry g, boolean overlay) {
        int sw = img.getWidth(), sh = img.getHeight();
        double l = sx + (sx > 0 ? 2 : 0), t = sy + (sy > 0 ? 2 : 0);
        double r = sx + sw - (sx + sw < base.getWidth() ? 2 : 0), b = sy + sh - (sy + sh < base.getHeight() ? 2 : 0);
        if (overlay) { l = sx; t = sy; r = sx + sw; b = sy + sh; }
        int x0 = (int) Math.ceil((g.ix + g.is * l) * g.ds), y0 = (int) Math.ceil((g.iy + g.is * t) * g.ds);
        int x1 = (int) Math.floor((g.ix + g.is * r) * g.ds), y1 = (int) Math.floor((g.iy + g.is * b) * g.ds);
        x0 = Math.max(0, x0); y0 = Math.max(0, y0);
        x1 = Math.min((int) Math.ceil(g.lw * g.ds), x1); y1 = Math.min((int) Math.ceil(g.lh * g.ds), y1);
        if (x1 <= x0 || y1 <= y0) return null;
        BufferedImage out = new BufferedImage(x1 - x0, y1 - y0, overlay ? BufferedImage.TYPE_INT_ARGB_PRE : BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = Ui.smooth(out.getGraphics());      // the backdrop layer's hints, so the pixels match
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.translate(-x0, -y0);
        g2.scale(g.ds, g.ds);
        AffineTransform logical = g2.getTransform();
        g2.translate(g.ix, g.iy);
        g2.scale(g.is, g.is);
        g2.drawImage(img, sx, sy, null);
        if (!overlay) {
            g2.setTransform(logical);
            washes.paint(g2, g.lw, g.lh, g.w, g.light);
        }
        g2.dispose();
        return new Patch(out, x0, y0, g.key);
    }
}

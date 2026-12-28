package com.sunclient.module.mods;

import com.sunclient.util.NowPlaying;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * The Skybeat display, the 1.8.9 one: cover art with the song, artist, progress bar and buttons beside it,
 * floating in the sky {@link #D} blocks away like the sun. Overhead it turns with you so it always reads the
 * right way up; it can also be dragged to a fixed spot. Right-click a button to use it.
 *
 * The card is painted with Java2D into a texture ~30 times a second on a background thread;
 * {@link com.sunclient.hooks.SkyGpu} draws it as one quad in the sky pass (terrain and clouds pass in front).
 */
final class SkybeatCard {
    static final int NONE = 0, PREV = 1, PLAY = 2, NEXT = 3, BAR = 4, BODY = 5;

    static final float W = 330, H = 120, D = 100, M = 24;
    private static final float AX = 14, AY = 14, ART = 92, ART_R = 9;
    private static final float COL_R = W - 16, DISC_R = ART / 2f - 3f, LABEL_R = 17;
    /** How far the playing disc slides out: its whole label clears the cover, so you can see it spin. */
    private static final float DISC_OUT = ART / 2f + LABEL_R + 1;
    private static final float BAR_Y = 74, CY = 101, GAP = 32;
    /** Where the text beside the cover starts (further right with the disc on), its width and its middle. */
    private float colX = 152, colW = COL_R - colX, midX = colX + colW / 2f;
    /** The middle of the cover and of the sun (Rays sky), the sun's size and how much of it the cover fills. */
    private static final float MX = AX + ART / 2f, MY = AY + ART / 2f, SUN_R = 46, IN_R = 37.5f;
    /** 0 = only the cover (or the sun), 1 = the song, progress bar and buttons beside it are out. */
    private float open;
    private long lookedAt;
    private static final float UNIT = 0.24f;            // blocks per layout unit at 100% size
    /** Texture pixels per layout unit: 2, 3 or 5, whatever comes closest to the card's size on screen. */
    private volatile int wantedK = 3;
    /** The size of the painted picture (hold {@link #lock}). */
    int tw, th;

    private final Skybeat mod;
    private final Minecraft mc = Minecraft.getInstance();

    private float dt, time, alpha, hint, discOut = 0.25f, discAngle, discSpeed, barPointer;
    private final float[] hover = new float[6], pulse = new float[6], eq = new float[4];
    float curAz, curEl = 90f;
    private boolean placed, dragging;
    private int hovered = NONE;
    private String hintText = "";

    private BufferedImage cover;           // square cover, the current song
    private BufferedImage coverBefore;
    private float artFade = 1f;
    private int artVersion = -1;

    private String trackKey = "";
    private String[] cur = {"", "", ""}, prev = {"", "", ""};
    private float textFade = 1f;

    // painting
    private BufferedImage canvas;
    int[] pixels;                       // red, green, blue, alpha bytes
    final Object lock = new Object();
    volatile boolean fresh;
    private volatile long wantedAt;
    private Thread worker;
    private Graphics2D g;
    private boolean shadow;
    private static final Font[] FONTS = new Font[4];       // regular, medium, semibold, bold

    SkybeatCard(Skybeat mod) { this.mod = mod; }

    void reset() { alpha = 0; hovered = NONE; hint = 0; }

    boolean visible() { return alpha > 0.6f; }
    float alpha() { return alpha; }

    void pulse(int id) { pulse[id] = 1f; }

    // ------------------------------------------------------------------ per frame

    void frame(float dt) {
        this.dt = dt;
        time += dt;
        NowPlaying.Track t = NowPlaying.track();
        boolean show = mc.level != null && (mod.ownSun() || mod.player.on() && (t != null || NowPlaying.error() != null));
        alpha = approach(alpha, show ? 1f : 0f, 0.35f);
        if (t != null) {
            String key = t.app + ":" + t.id + ":" + t.title;
            if (!key.equals(trackKey)) {
                trackKey = key;
                prev = cur;
                cur = new String[]{t.title, t.artist, t.album};
                textFade = prev[0].isEmpty() ? 1f : 0f;
            }
        }
        if (NowPlaying.artVersion() != artVersion) {
            artVersion = NowPlaying.artVersion();
            BufferedImage a = NowPlaying.art();
            if (a != null) { coverBefore = cover; cover = square(a); artFade = coverBefore == null ? 1f : 0f; }
        }
        textFade = Math.min(1f, textFade + dt / 0.7f);
        artFade = Math.min(1f, artFade + dt / 1.1f);

        boolean playing = t != null && t.playing();
        long now = System.nanoTime();
        if (hovered != NONE) lookedAt = now;
        boolean out = mod.player.on() && (t != null || NowPlaying.error() != null) && (mod.folds.is("Always") || lookedAt != 0 && now - lookedAt < 600_000_000L);
        open = approach(open, out ? 1f : 0f, out ? 0.12f : 0.2f);
        if (out && open > 0.995f) open = 1f;
        colX = mod.sunSky() ? 126 : mod.vinyl.on() && t != null ? AX + ART / 2f + DISC_OUT + DISC_R + 11 : 152;
        colW = COL_R - colX;
        midX = colX + colW / 2f;
        discOut = approach(discOut, playing ? 1f : 0.25f, 0.45f);
        discSpeed = approach(discSpeed, playing ? 1f : 0f, 0.6f);
        discAngle = (discAngle + discSpeed * dt * 200f) % 360f;
        for (int i = 0; i < eq.length; i++) {
            float target = playing
                    ? 0.22f + 0.78f * Math.abs((float) Math.sin(time * (4.7f + i * 1.9f) + i * 1.3f))
                            * (0.55f + 0.45f * Math.abs((float) Math.sin(time * 1.1f + i * 2.1f)))
                    : 0.16f;
            eq[i] = approach(eq[i], target, 0.07f);
        }

        hovered = NONE;
        Entity view = mc.getCameraEntity();
        if (!dragging && mc.gui.screen() == null && view != null && alpha > 0.05f && !blocked(view)) {
            float[] p = toPanel(view.getViewVector(1f));
            hovered = hit(p);
            if (t == null && hovered != BODY && hovered != PLAY) hovered = NONE;
            if (hovered == BAR) barPointer = barFraction(p);
            if (hovered != NONE) hintText = label(hovered, t);
        }
        if (dragging) { hovered = BODY; hintText = "Scroll to resize, release to place"; }
        for (int i = 0; i < hover.length; i++) {
            hover[i] = approach(hover[i], hovered == i ? 1f : 0f, 0.08f);
            pulse[i] = Math.max(0f, pulse[i] - dt * 3f);
        }
        hint = approach(hint, hovered != NONE || dragging ? 1f : 0f, 0.1f);
        place();
    }

    /** True if a block is between you and the sky in the look direction. */
    boolean blocked(Entity view) {
        if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) return true;
        return view.pick(160, 1f, false).getType() != HitResult.Type.MISS;
    }

    private void place() {
        Entity view = mc.getCameraEntity();
        if (dragging && (view == null || mc.gui.screen() != null || !mc.options.keyUse.isDown())) endDrag();
        float az, el, tau;
        if (dragging) {
            az = view.getYRot() + 180f;
            el = Skybeat.clamp(-view.getXRot(), 10f, 90f);
            tau = 0.06f;
        } else if (mod.position.is("Overhead")) {
            az = view != null ? view.getYRot() + 180f : curAz;
            el = mod.height.get().floatValue();
            tau = 0.35f;
        } else {
            az = mod.azimuth.get().floatValue();
            el = mod.height.get().floatValue();
            tau = 0.3f;
        }
        if (!placed) { curAz = az; curEl = el; placed = view != null; return; }
        float k = 1f - (float) Math.exp(-dt / tau);
        float d = ((az - curAz) % 360f + 540f) % 360f - 180f;
        curAz = ((curAz + d * k) % 360f + 360f) % 360f;
        curEl += (el - curEl) * k;
    }

    boolean dragging() { return dragging; }

    void beginDrag() { dragging = true; }

    boolean endDrag() {
        if (!dragging) return false;
        dragging = false;
        mod.savePosition(curAz, curEl);
        return true;
    }

    private float approach(float cur, float target, float tau) {
        return cur + (target - cur) * (1f - (float) Math.exp(-dt / tau));
    }

    // ------------------------------------------------------------------ placement + hit testing

    float scale() { return UNIT * mod.size.get().floatValue() / 100f * (mod.sunSky() ? 1.5f : 1f); }

    /** Where a look direction meets the card, in layout units, or null if it points away. */
    float[] toPanel(Vec3 look) {
        double phi = Math.toRadians(-curAz), e = Math.toRadians(curEl);
        double sp = Math.sin(phi), cp = Math.cos(phi), se = Math.sin(e), ce = Math.cos(e);
        double[] xl = {cp, 0, -sp}, yl = {sp * se, ce, cp * se}, zl = {sp * ce, -se, cp * ce};
        double dz = look.x * zl[0] + look.y * zl[1] + look.z * zl[2];
        if (dz > -1e-3) return null;
        double t = -D / dz;
        double qx = look.x * t, qy = look.y * t, qz = look.z * t;
        double lx = qx * xl[0] + qy * xl[1] + qz * xl[2], ly = qx * yl[0] + qy * yl[1] + qz * yl[2];
        float s = scale();
        return new float[]{(float) (lx / s + pivot()), (float) (-ly / s + H / 2f)};
    }

    /** The part of the card that points at its spot in the sky: the sun, the closed cover, or the middle of the open card. */
    private float pivot() {
        if (mod.sunSky()) return MX;
        float shut = mod.vinyl.on() ? MX + discOut * DISC_OUT / 2f : MX;
        return shut + (W / 2f - shut) * ease(open);
    }

    /** The sun's size in the sky, degrees. */
    float sunRadius() { return (float) Math.toDegrees(Math.atan(SUN_R * mod.pulse() * scale() / D)); }

    int hit(float[] p) {
        if (p == null) return NONE;
        float x = p[0], y = p[1];
        if (open < 0.6f) {
            float right = mod.vinyl.on() && !mod.sunSky() ? MX + discOut * DISC_OUT + DISC_R : AX + ART;
            return mod.sunSky() ? dist(x, y, MX, MY) <= SUN_R + 5 ? BODY : NONE
                    : x >= AX - 6 && x <= right + 6 && y >= AY - 6 && y <= AY + ART + 6 ? BODY : NONE;
        }
        if (dist(x, y, midX, CY) <= 14) return PLAY;
        if (dist(x, y, midX - GAP, CY) <= 12) return PREV;
        if (dist(x, y, midX + GAP, CY) <= 12) return NEXT;
        if (x >= colX - 3 && x <= COL_R + 3 && y >= BAR_Y - 6 && y <= BAR_Y + 8) return BAR;
        if (x >= AX - 6 && x <= COL_R + 6 && y >= AY - 6 && y <= AY + ART + 6) return BODY;
        return NONE;
    }

    float barFraction(float[] p) { return p == null ? 0 : Skybeat.clamp((p[0] - colX) / colW, 0, 1); }

    private static float dist(float x, float y, float cx, float cy) {
        return (float) Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy));
    }

    /** The card's transform from the sky's view matrix: turn to the spot, step out D blocks, layout units, y down. */
    org.joml.Matrix4f transform(org.joml.Matrix4f view) {
        float s = scale();
        return view.rotateY((float) Math.toRadians(-curAz)).rotateX((float) Math.toRadians(curEl))
                .translate(0, 0, -D).rotateX((float) Math.PI).scale(s, s, s).translate(-pivot(), -H / 2f, 0);
    }

    // ------------------------------------------------------------------ painting (worker thread)

    /** Called while the sky is drawn. */
    void wanted() {
        wantedAt = System.nanoTime();
        float px = mc.getWindow().getHeight() / (2 * D * (float) Math.tan(Math.toRadians(mc.options.fov().get() / 2.0))) * scale();
        wantedK = px > (wantedK == 5 ? 3f : 3.6f) ? 5 : px > (wantedK == 2 ? 2.1f : 1.8f) ? 3 : 2;     // far too many pixels look jagged, too
        if (worker != null && worker.isAlive()) return;
        synchronized (lock) { paint(); }
        fresh = true;
        worker = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(mod.beat.on() ? 18 : 33);
                    if (System.nanoTime() - wantedAt > 500_000_000L || fresh) continue;
                    synchronized (lock) { paint(); }
                    fresh = true;
                } catch (InterruptedException e) {
                    return;
                } catch (Throwable t) {
                    // a half-updated track must never kill the painter
                }
            }
        }, "Sun Skybeat card");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    private void paint() {
        int k = wantedK;
        if (canvas == null || tw != Math.round((W + 2 * M) * k)) {
            tw = Math.round((W + 2 * M) * k);
            th = Math.round((H + 2 * M) * k);
            canvas = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
            pixels = new int[tw * th];
        }
        g = canvas.createGraphics();
        try {
            g.setComposite(AlphaComposite.Clear);
            g.fillRect(0, 0, tw, th);
            g.setComposite(AlphaComposite.SrcOver);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.scale(k, k);
            g.translate(M, M);
            draw(NowPlaying.track());
        } finally {
            g.dispose();
        }
        int[] src = ((DataBufferInt) canvas.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < src.length; i++) { int p = src[i]; pixels[i] = p & 0xFF00FF00 | p >> 16 & 255 | (p & 255) << 16; }
    }

    private void draw(NowPlaying.Track t) {
        float a = alpha;
        java.awt.geom.AffineTransform at = g.getTransform();
        float big = mod.pulse();
        g.translate(MX, MY);
        g.scale(big, big);
        g.translate(-MX, -MY);
        if (mod.sunSky()) drawSun(a);
        else drawCover(a);
        g.setTransform(at);

        // it slides out of the cover when you look at it
        float o = ease(open);
        if (o > 0.01f && (t != null || NowPlaying.error() != null)) {
            g.translate((o - 1f) * 28f + 0.7, 0.9);
            shadow = true;
            try { content(t, a * o); } finally { shadow = false; }
            g.translate(-0.7, -0.9);
            try { content(t, a * o); } finally { g.setTransform(at); }
        }

        if (hint > 0.01f) {
            String s = "Right-click  ·  " + hintText;
            float tw = width(s, 7f, 2), pw = tw + 20, px = (mod.sunSky() ? MX + (W / 2f - MX) * ease(open) : pivot()) - pw / 2f, py = AY + ART + 12;
            fillRounded(px, py, pw, 16, 8, Skybeat.argb(new float[]{0, 0, 0}, 0.5f * hint * a));
            txt(s, px + 10, py + (16 - 7f) / 2f, 7f, 2, white(hint * a));
        }
    }

    /** The square cover, with the record half behind it if you like. */
    private void drawCover(float a) {
        if (mod.vinyl.on()) drawDisc(MX + discOut * DISC_OUT, MY, DISC_R, LABEL_R, a);
        for (int i = 3; i >= 1; i--) {
            float gg = i * 1.6f;
            fillRounded(AX - gg + 1, AY - gg + 2.5f, ART + gg * 2, ART + gg * 2, ART_R + gg, Skybeat.argb(new float[]{0, 0, 0}, 0.1f * a));
        }
        if (cover == null) placeholder(a);
        else {
            if (artFade < 1f && coverBefore != null) art(coverBefore, a);
            art(cover, a * ease(artFade));
        }
        strokeRounded(AX, AY, ART, ART, ART_R, 0.6f, Skybeat.argb(new float[]{1, 1, 1}, 0.14f * a));
    }

    /** The Rays sky's sun with the cover in it; the record fills it if the vinyl disc is on. The light around it is {@link com.sunclient.sky.SunRays}. */
    private void drawSun(float a) {
        disk(MX, MY, SUN_R, Skybeat.argb(Skybeat.mix(new float[]{1f, 0.90f, 0.70f}, mod.accent, 0.12f), a));
        disk(MX, MY, SUN_R - 1.6f, Skybeat.argb(new float[]{1f, 0.95f, 0.82f}, a));
        disk(MX, MY, SUN_R - 4f, Skybeat.argb(new float[]{1f, 0.985f, 0.93f}, a));
        if (NowPlaying.track() == null || !(cover != null)) return;
        if (mod.vinyl.on()) drawDisc(MX, MY, IN_R, IN_R * 0.62f, a);
        else {
            if (artFade < 1f && coverBefore != null) label(coverBefore, MX, MY, IN_R, 0, a);
            label(cover, MX, MY, IN_R, 0, a * ease(artFade));
        }
        ring(MX, MY, IN_R, 1.2f, 0, 360, Skybeat.argb(new float[]{1f, 0.97f, 0.88f}, 0.75f * a));      // its light runs over the edge
        ring(MX, MY, IN_R - 1.6f, 2f, 0, 360, Skybeat.argb(new float[]{1f, 0.95f, 0.82f}, 0.22f * a));
    }

    private void content(NowPlaying.Track t, float a) {
        float[] acc = mod.accent;
        boolean mac = System.getProperty("os.name", "").toLowerCase().contains("mac");
        boolean win = System.getProperty("os.name", "").toLowerCase().contains("win");
        if (t == null && !mac && !win) {
            txt("Music needs macOS or Windows", colX, 30, 13, 3, white(a));
            txt("Not on this system yet", colX, 48, 7.5f, 1, white(0.85f * a));
            return;
        }
        if (t == null && win) {
            txt("Nothing playing", colX, 30, 13, 3, white(a));
            txt("Play something in Spotify, a browser or any player", colX, 48, 7.5f, 1, white(0.85f * a));
            return;
        }
        if (t == null && NowPlaying.error() == null) {
            txt("Nothing playing", colX, 30, 13, 3, white(a));
            txt("Play something in Spotify, Music, a browser or any player", colX, 48, 7.5f, 1, white(0.85f * a));
            return;
        }
        if (t == null) {
            txt("Allow music control", colX, 30, 13, 3, white(a));
            txt("System Settings → Privacy & Security", colX, 48, 7.5f, 1, white(0.85f * a));
            txt("→ Automation → Sun Client → Spotify / Music", colX, 59, 7.5f, 1, white(0.85f * a));
            return;
        }
        boolean playing = t.playing();
        int accA = Skybeat.argb(acc, a);
        for (int i = 0; i < eq.length; i++) {
            float bh = 1.5f + 6.5f * eq[i];
            rect(colX + i * 3.1f, 23.2f - bh, 1.9f, bh, accA);
        }
        spaced(playing ? "NOW PLAYING" : "PAUSED", colX + 15, 16.6f, 6.2f, 3, accA, 0.9f);
        String app = "Music".equals(t.app) ? "APPLE MUSIC" : t.app.toUpperCase();
        float aw = spacedWidth(app, 5.6f, 2, 0.8f);
        spaced(app, COL_R - aw, 16.6f, 5.6f, 2, white(0.6f * a), 0.8f);

        float f = ease(textFade);
        if (f < 1f) textBlock(prev, -f * 6f, a * (1f - f));
        textBlock(cur, (1f - f) * 6f, a * f);

        double pos = NowPlaying.position();
        float frac = t.duration > 0 ? (float) Math.min(1, pos / t.duration) : 0;
        float hb = hover[BAR];
        float bh = 2.4f + hb * 0.8f;
        fillRounded(colX, BAR_Y, colW, bh, bh / 2f, white(0.3f * a));
        if (hb > 0.01f && barPointer > frac) fillRounded(colX, BAR_Y, colW * barPointer, bh, bh / 2f, white(0.25f * hb * a));
        fillRounded(colX, BAR_Y, Math.max(bh, colW * frac), bh, bh / 2f, accA);
        disk(colX + colW * frac, BAR_Y + bh / 2f, 2.3f + 1.6f * hb, white(a));
        txt(clock(pos), colX, BAR_Y + 6, 6.3f, 1, white(0.75f * a));
        String left = "-" + clock(Math.max(0, t.duration - pos));
        txt(left, COL_R - width(left, 6.3f, 1), BAR_Y + 6, 6.3f, 1, white(0.75f * a));
        drawControls(playing, a);
    }

    private void textBlock(String[] s, float dy, float a) {
        if (a <= 0.01f || s[0].isEmpty()) return;
        txt(trim(s[0], colW, 15, 3), colX, 27 + dy, 15, 3, white(a));
        txt(trim(s[1], colW, 9.5f, 1), colX, 46.5f + dy, 9.5f, 1, white(0.9f * a));
        txt(trim(s[2], colW, 7.2f, 0), colX, 58.5f + dy, 7.2f, 0, white(0.7f * a));
    }

    private void drawControls(boolean playing, float a) {
        float[] acc = mod.accent;
        int ink = Skybeat.argb(Skybeat.mix(acc, new float[]{0, 0, 0}, 0.82f), a);
        float hp = hover[PLAY], r = 11.5f + 1.3f * hp + 2.2f * pulse[PLAY];
        if (hp > 0.01f) ring(midX, CY, r + 3.2f, 1f, 0, 360, Skybeat.argb(acc, 0.7f * hp * a));
        disk(midX, CY, r, white(a));
        if (playing) {
            rect(midX - 4.3f, CY - 4.6f, 2.8f, 9.2f, ink);
            rect(midX + 1.5f, CY - 4.6f, 2.8f, 9.2f, ink);
        } else tri(midX - 3f, CY - 5.4f, midX - 3f, CY + 5.4f, midX + 5.8f, CY, ink);

        boolean seek = mod.arrows.is("Seek 10 s");
        for (int side = -1; side <= 1; side += 2) {
            int id = side < 0 ? PREV : NEXT;
            float x = midX + side * GAP, h = hover[id];
            if (h > 0.01f || pulse[id] > 0.01f) disk(x, CY, 10.5f + pulse[id] * 2f, white((0.14f * h + 0.25f * pulse[id]) * a));
            int c = white((0.72f + 0.28f * h) * a);
            float d = side;
            if (seek) {
                tri(x - d * 0.5f, CY - 4, x - d * 0.5f, CY + 4, x + d * 5.5f, CY, c);
                tri(x - d * 6.5f, CY - 4, x - d * 6.5f, CY + 4, x - d * 0.5f, CY, c);
            } else {
                tri(x - d * 3.8f, CY - 4.2f, x - d * 3.8f, CY + 4.2f, x + d * 3.4f, CY, c);
                rect(side > 0 ? x + 3.6f : x - 5.2f, CY - 4.2f, 1.6f, 8.4f, c);
            }
        }
    }

    private void drawDisc(float cx, float cy, float r, float in, float a) {
        disk(cx, cy, r, Skybeat.argb(new float[]{0.045f, 0.045f, 0.055f}, a));
        for (float gg = r - 3; gg > in + 1; gg -= 3.6f) ring(cx, cy, gg, 0.45f, 0, 360, white(0.055f * a));
        ring(cx, cy, r - 0.4f, 0.8f, 0, 360, white(0.09f * a));
        // light streaks and the label turn with the record
        float mid = (r + in) / 2f, band = r - in - 3;
        for (int i = 0; i < 2; i++) {
            ring(cx, cy, mid, band, discAngle + i * 180, 34, white(0.07f * a));
            ring(cx, cy, mid, band, discAngle + 9 + i * 180, 16, white(0.10f * a));
        }
        disk(cx, cy, in, Skybeat.argb(mod.accent, a));
        if (cover != null) label(cover, cx, cy, in - 1, discAngle, a);
        disk(cx, cy, 3.4f, Skybeat.argb(new float[]{0.045f, 0.045f, 0.055f}, a));
        disk(cx, cy, 1.5f, white(0.75f * a));
    }

    private void placeholder(float a) {
        if (a <= 0.01f) return;
        fillRounded(AX, AY, ART, ART, ART_R, Skybeat.argb(Skybeat.mix(mod.accent, new float[]{0, 0, 0}, 0.6f), a));
        int c = white(0.55f * a);
        disk(AX + 39, AY + 60, 7.5f, c);
        rect(AX + 44.8f, AY + 26, 2.2f, 34, c);
        tri(AX + 47f, AY + 26, AX + 47f, AY + 38, AX + 58f, AY + 32, c);
    }

    // ------------------------------------------------------------------ primitives

    private int shade(int c) { return shadow ? ((Math.round(((c >>> 24) & 255) * 0.35f)) << 24) : c; }

    private void color(int c) {
        c = shade(c);
        g.setColor(new java.awt.Color((c >> 16) & 255, (c >> 8) & 255, c & 255, (c >>> 24) & 255));
    }

    private void fillRounded(float x, float y, float w, float h, float r, int c) {
        if ((c >>> 24) == 0) return;
        color(c);
        g.fill(new RoundRectangle2D.Float(x, y, w, h, r * 2, r * 2));
    }

    private void strokeRounded(float x, float y, float w, float h, float r, float t, int c) {
        color(c);
        g.setStroke(new BasicStroke(t));
        g.draw(new RoundRectangle2D.Float(x, y, w, h, r * 2, r * 2));
    }

    private void rect(float x, float y, float w, float h, int c) { color(c); g.fill(new Rectangle2D.Float(x, y, w, h)); }

    private void tri(float x1, float y1, float x2, float y2, float x3, float y3, int c) {
        color(c);
        Path2D.Float p = new Path2D.Float();
        p.moveTo(x1, y1); p.lineTo(x2, y2); p.lineTo(x3, y3); p.closePath();
        g.fill(p);
    }

    private void disk(float cx, float cy, float r, int c) { color(c); g.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2)); }

    private void ring(float cx, float cy, float r, float t, float start, float sweep, int c) {
        color(c);
        g.setStroke(new BasicStroke(t));
        g.draw(new Arc2D.Float(cx - r, cy - r, r * 2, r * 2, -start, -sweep, Arc2D.OPEN));
    }

    private void art(BufferedImage img, float a) {
        if (a <= 0.01f || shadow) return;
        java.awt.Shape clip = g.getClip();
        java.awt.Composite comp = g.getComposite();
        g.clip(new RoundRectangle2D.Float(AX, AY, ART, ART, ART_R * 2, ART_R * 2));
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Skybeat.clamp(a, 0, 1)));
        g.drawImage(img, Math.round(AX), Math.round(AY), Math.round(ART), Math.round(ART), null);
        g.setComposite(comp);
        g.setClip(clip);
    }

    /** The cover, round: the record's label (turned with it) or the inside of the sun. */
    private void label(BufferedImage img, float cx, float cy, float r, float turn, float a) {
        if (a <= 0.01f || shadow) return;
        java.awt.Shape clip = g.getClip();
        java.awt.Composite comp = g.getComposite();
        java.awt.geom.AffineTransform at = g.getTransform();
        g.clip(new java.awt.geom.Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Skybeat.clamp(a, 0, 1)));
        g.rotate(Math.toRadians(turn), cx, cy);
        g.translate(cx - r, cy - r);
        g.scale(r * 2 / img.getWidth(), r * 2 / img.getHeight());
        g.drawImage(img, 0, 0, null);
        g.setTransform(at);
        g.setComposite(comp);
        g.setClip(clip);
    }

    private static Font font(int weight, float size) {
        Font f = FONTS[weight];
        if (f == null) {
            String[] names = {"inter-regular", "inter-medium", "inter-semibold", "inter-bold"};
            try (java.io.InputStream in = SkybeatCard.class.getResourceAsStream("/assets/sunclient/font/" + names[weight] + ".ttf")) {
                f = Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (Exception e) {
                f = new Font(Font.SANS_SERIF, weight >= 2 ? Font.BOLD : Font.PLAIN, 12);
            }
            FONTS[weight] = f;
        }
        return f.deriveFont(size * 1.22f);
    }

    /** Text with its top at y (the size is the cap-to-descender height, like Sun's own Text). */
    private void txt(String s, float x, float y, float size, int weight, int c) {
        if (s == null || s.isEmpty()) return;
        color(c);
        Font f = font(weight, size);
        g.setFont(f);
        java.awt.FontMetrics fm = g.getFontMetrics();
        new java.awt.font.TextLayout(s, f, g.getFontRenderContext()).draw(g, x, y + fm.getAscent() * 0.86f);
    }

    private float width(String s, float size, int weight) {
        return (float) font(weight, size).getStringBounds(s, new java.awt.font.FontRenderContext(null, true, true)).getWidth();
    }

    private String trim(String s, float max, float size, int weight) {
        if (s == null) return "";
        if (width(s, size, weight) <= max) return s;
        while (s.length() > 1 && width(s + "…", size, weight) > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private void spaced(String s, float x, float y, float size, int weight, int c, float spacing) {
        for (int i = 0; i < s.length(); i++) {
            String ch = s.substring(i, i + 1);
            txt(ch, x, y, size, weight, c);
            x += width(ch, size, weight) + spacing;
        }
    }

    private float spacedWidth(String s, float size, int weight, float spacing) {
        float w = 0;
        for (int i = 0; i < s.length(); i++) w += width(s.substring(i, i + 1), size, weight) + spacing;
        return w - spacing;
    }

    private static BufferedImage square(BufferedImage src) {
        int s = Math.min(src.getWidth(), src.getHeight());
        BufferedImage out = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gg = out.createGraphics();
        gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        gg.drawImage(src, 0, 0, 256, 256, (src.getWidth() - s) / 2, (src.getHeight() - s) / 2, (src.getWidth() + s) / 2, (src.getHeight() + s) / 2, null);
        gg.dispose();
        return out;
    }

    private String label(int id, NowPlaying.Track t) {
        boolean seek = mod.arrows.is("Seek 10 s");
        if (id == BODY) return "Hold to drag";
        if (t == null) return "Play";
        switch (id) {
            case PREV: return seek ? "Rewind 10 s" : "Previous";
            case PLAY: return t.playing() ? "Pause" : "Play";
            case NEXT: return seek ? "Forward 10 s" : "Next";
            case BAR: return "Seek to " + clock(barPointer * t.duration);
            default: return "";
        }
    }

    private static int white(float a) { return (Math.round(Skybeat.clamp(a, 0, 1) * 255) << 24) | 0xFFFFFF; }

    private static float ease(float t) { return t * t * (3f - 2f * t); }

    private static String clock(double seconds) {
        int s = (int) Math.max(0, seconds);
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }
}

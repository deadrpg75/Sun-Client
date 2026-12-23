package com.sunclient.module.mods;

import com.sunclient.module.Module;
import com.sunclient.module.Module.Category;
import com.sunclient.module.Setting;
import com.sunclient.util.NowPlaying;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * Skybeat: whatever Spotify or Apple Music is playing paints the sky and fog with the album cover's colours (or a
 * preset) in one of several patterns ({@link SkybeatDome}), fading between songs, and the song floats in the sky
 * with its controls ({@link SkybeatCard}): right-click a button to use it, right-click and hold the card to move it.
 */
public class Skybeat extends Module {
    public final Setting.Choice theme = add(new Setting.Choice("Sky colours", "Album cover",
            "Album cover", "Custom", "Sunset", "Ocean", "Neon", "Sakura", "Midnight", "Vanilla"));
    public final Setting.Num hue = add(new Setting.Num("Custom hue", 265, 0, 360, 5).suffix("°"));
    public final Setting.Num saturation = add(new Setting.Num("Custom saturation", 65, 0, 100, 5).suffix("%"));
    public final Setting.Choice style = add(new Setting.Choice("Sky style", "Aurora", "Aurora", "Nebula", "Rays", "Waves", "Swirl", "Gradient", "Plain"));
    public final Setting.Bool motion = add(new Setting.Bool("Sky motion", true));
    public final Setting.Num strength = add(new Setting.Num("Sky tint", 85, 0, 100, 5).suffix("%"));
    public final Setting.Num transition = add(new Setting.Num("Transition", 4, 1, 10, 0.5).suffix(" s"));
    public final Setting.Bool fog = add(new Setting.Bool("Tint fog", true));
    public final Setting.Bool player = add(new Setting.Bool("Sky player", true));
    public final Setting.Choice position = add(new Setting.Choice("Position", "Overhead", "Overhead", "Fixed"));
    public final Setting.Num azimuth = add(new Setting.Num("Direction", 0, 0, 359, 1).suffix("°"));
    public final Setting.Num height = add(new Setting.Num("Elevation", 90, 10, 90, 1).suffix("°"));
    public final Setting.Num size = add(new Setting.Num("Size", 100, 50, 160, 5).suffix("%"));
    public final Setting.Choice arrows = add(new Setting.Choice("Arrow buttons", "Skip track", "Skip track", "Seek 10 s"));
    public final Setting.Bool vinyl = add(new Setting.Bool("Vinyl disc", false));

    private static final String[] PRESET_NAMES = {"Sunset", "Ocean", "Neon", "Sakura", "Midnight"};
    private static final float[][][] PRESETS = {
            {{0.38f, 0.26f, 0.64f}, {1.00f, 0.55f, 0.34f}, {0.95f, 0.36f, 0.52f}, {1.00f, 0.80f, 0.45f}},
            {{0.10f, 0.42f, 0.80f}, {0.36f, 0.84f, 0.88f}, {0.12f, 0.62f, 0.66f}, {0.62f, 0.78f, 1.00f}},
            {{0.16f, 0.10f, 0.42f}, {1.00f, 0.22f, 0.70f}, {0.18f, 0.90f, 1.00f}, {0.60f, 0.30f, 1.00f}},
            {{0.94f, 0.60f, 0.76f}, {1.00f, 0.86f, 0.90f}, {0.80f, 0.50f, 0.86f}, {1.00f, 0.72f, 0.62f}},
            {{0.06f, 0.07f, 0.22f}, {0.30f, 0.22f, 0.55f}, {0.12f, 0.28f, 0.52f}, {0.50f, 0.32f, 0.62f}},
    };

    final float[][] colors = new float[4][3];
    final float[] horizon = new float[3], accent = {1, 1, 1};
    /** How bright vanilla's sky is right now (day / night / rain), for the dome. */
    volatile float lastLight = 1f;
    private final SkybeatDome dome = new SkybeatDome(this);
    private final SkybeatCard card = new SkybeatCard(this);
    private com.sunclient.hooks.SkyGpu domeGpu, cardGpu;
    private float amount;
    private long lastFrame;
    private float[][] album;
    private int artVersion = -1;

    public Skybeat() { super("skybeat", "Skybeat", "Album cover paints the sky", Category.VISUAL, false); }

    @Override protected void onEnable() { NowPlaying.start(); }
    @Override protected void onDisable() { NowPlaying.stop(); amount = 0; card.reset(); }

    // ------------------------------------------------------------------ colours

    private void frame() {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0 : Math.min(0.25f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        if (NowPlaying.artVersion() != artVersion) {
            artVersion = NowPlaying.artVersion();
            BufferedImage art = NowPlaying.art();
            if (art != null) album = palette(art);
        }
        float[][] target = target();
        float k = 1f - (float) Math.exp(-dt / (transition.get().floatValue() / 3f));
        if (target != null) {
            boolean snap = amount < 0.002f;
            for (int i = 0; i < 4; i++) for (int c = 0; c < 3; c++)
                colors[i][c] = snap ? target[i][c] : colors[i][c] + (target[i][c] - colors[i][c]) * k;
            amount += (1f - amount) * k;
        } else amount += (0f - amount) * k;
        for (int c = 0; c < 3; c++) horizon[c] = (colors[0][c] * 0.55f + colors[1][c] * 0.45f) * 0.82f + 0.18f;
        float[] a = accentOf(target != null ? target[1] : new float[]{1, 1, 1});
        for (int c = 0; c < 3; c++) accent[c] += (a[c] - accent[c]) * k;
        dome.frame(dt);
        card.frame(dt);
    }

    private float[][] target() {
        if (theme.is("Vanilla")) return null;
        if (theme.is("Album cover")) return NowPlaying.track() == null ? null : album;
        if (theme.is("Custom")) {
            float h = hue.get().floatValue() / 360f, s = saturation.get().floatValue() / 100f;
            return new float[][]{hsb(h, s, 0.82f), hsb(h + 0.08f, s * 0.8f, 0.95f), hsb(h - 0.07f, s, 0.62f), hsb(h + 0.02f, s * 0.45f, 1f)};
        }
        for (int i = 0; i < PRESET_NAMES.length; i++) if (theme.is(PRESET_NAMES[i])) return PRESETS[i];
        return null;
    }

    /** The cover's main colour and three other distinct ones, by hue buckets weighted by saturation. */
    private static float[][] palette(BufferedImage img) {
        float[] weight = new float[24];
        float[][] sum = new float[24][3];
        int step = Math.max(1, Math.min(img.getWidth(), img.getHeight()) / 48);
        for (int y = 0; y < img.getHeight(); y += step) for (int x = 0; x < img.getWidth(); x += step) {
            int p = img.getRGB(x, y);
            float r = ((p >> 16) & 255) / 255f, g = ((p >> 8) & 255) / 255f, b = (p & 255) / 255f;
            float[] h = Color.RGBtoHSB((p >> 16) & 255, (p >> 8) & 255, p & 255, null);
            int bucket = Math.min(23, (int) (h[0] * 24));
            float w = 0.15f + h[1] * h[2];
            weight[bucket] += w;
            sum[bucket][0] += r * w; sum[bucket][1] += g * w; sum[bucket][2] += b * w;
        }
        float[][] picked = new float[4][];
        int n = 0;
        boolean[] used = new boolean[24];
        while (n < 4) {
            int best = -1;
            for (int i = 0; i < 24; i++) if (!used[i] && weight[i] > 0 && (best < 0 || weight[i] > weight[best])) best = i;
            if (best < 0) break;
            for (int d = -1; d <= 1; d++) used[(best + d + 24) % 24] = true;
            picked[n++] = new float[]{sum[best][0] / weight[best], sum[best][1] / weight[best], sum[best][2] / weight[best]};
        }
        if (n == 0) picked[n++] = new float[]{0.5f, 0.5f, 0.6f};
        float[] p = toHsb(picked[0]);
        float s = Math.min(p[1], 0.8f), v = s < 0.15f ? clamp(p[2], 0.4f, 0.72f) : clamp(p[2], 0.48f, 0.9f);
        float[][] fill = {hsb(p[0] + 0.07f, s * 0.8f, Math.min(1f, v + 0.15f)), hsb(p[0] - 0.06f, s, v * 0.7f), hsb(p[0], s * 0.45f, Math.min(1f, v + 0.28f))};
        float[][] pal = new float[4][];
        pal[0] = hsb(p[0], s, v);
        for (int i = 1; i < 4; i++) {
            if (i < n) { float[] o = toHsb(picked[i]); pal[i] = hsb(o[0], Math.min(o[1], 0.85f), clamp(o[2], 0.5f, 0.97f)); }
            else pal[i] = fill[i - 1];
        }
        return pal;
    }

    float tint() { return on() ? amount * strength.get().floatValue() / 100f : 0f; }

    /** Sky colour (0..1 RGB, changed in place): the dome and what fog mixes in. */
    public void sky(float[] rgb) {
        if (!on()) return;
        lastLight = clamp(Math.max(rgb[0], Math.max(rgb[1], rgb[2])) * 1.15f, 0f, 1f);
        frame();
        float k = tint();
        if (k > 0.001f) blend(rgb, colors[0], k, 0.08f);
    }

    /** Fog colour (0..1 RGB, in place). Not under water / lava or outside the overworld. */
    public void fog(float[] rgb) {
        Minecraft mc = Minecraft.getInstance();
        if (!on() || !fog.on() || mc.level == null || mc.level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        if (mc.player != null && (mc.player.isUnderWater() || mc.player.isInLava())) return;
        float k = tint();
        if (k > 0.001f) blend(rgb, horizon, k, 0.06f);
    }

    private static void blend(float[] c, float[] t, float k, float floor) {
        float light = clamp(Math.max(c[0], Math.max(c[1], c[2])), floor, 1f);
        for (int i = 0; i < 3; i++) c[i] += (t[i] * light - c[i]) * k;
    }

    // ------------------------------------------------------------------ the song in the sky

    /** The old flat HUD card is gone: the player now floats in the sky itself (see {@link #drawSky}). */
    public void draw(GuiGraphicsExtractor g) {}

    private boolean domeWanted, cardWanted;

    /**
     * Before the sky pass: makes the GPU textures and uploads new pixels (26.x won't take uploads while a render
     * pass is open; 1.21.11 calls it from the draw itself).
     */
    public void prepareSky() {
        Minecraft mc = Minecraft.getInstance();
        domeWanted = on() && !style.is("Plain") && tint() > 0.003f && mc.level != null && mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD;
        cardWanted = on() && player.on() && mc.level != null && card.alpha() >= 0.004f;
        if (domeWanted) {
            dome.wanted();
            if (domeGpu == null) domeGpu = new com.sunclient.hooks.SkyGpu("Sun Skybeat sky", SkybeatDome.TW, SkybeatDome.TH, true, dome.mesh, dome.quads);
            if (dome.fresh) synchronized (dome.pixels) { domeGpu.upload(dome.pixels); dome.fresh = false; }
        }
        if (cardWanted) {
            card.wanted();
            if (cardGpu == null) {
                float m = SkybeatCard.M, w = SkybeatCard.W, h = SkybeatCard.H;
                cardGpu = new com.sunclient.hooks.SkyGpu("Sun Skybeat card", SkybeatCard.TW, SkybeatCard.TH, false,
                        new float[]{-m, -m, 0, 0, 0, -m, h + m, 0, 0, 1, w + m, h + m, 0, 1, 1, w + m, -m, 0, 1, 0}, 1);
            }
            if (card.fresh) synchronized (card.pixels) { cardGpu.upload(card.pixels); card.fresh = false; }
        }
    }

    /** In the sky pass, before the sun, moon and stars: the dome. {@code pass} is the version's render pass (or null). */
    public void drawDome(Object pass, org.joml.Matrix4f view) {
        if (pass == null) prepareSky();
        if (domeWanted && domeGpu != null) domeGpu.draw(pass, new org.joml.Matrix4f(view).rotateY((float) Math.toRadians(90)), 1f);
    }

    /** In the sky pass, after the stars: the player card. */
    public void drawSky(Object pass, org.joml.Matrix4f view) {
        if (pass == null) prepareSky();
        if (cardWanted && cardGpu != null) cardGpu.draw(pass, card.transform(new org.joml.Matrix4f(view)), 1f);
    }

    void savePosition(float az, float el) {
        position.set("Fixed");
        azimuth.set((double) Math.round(((az % 360) + 360) % 360));
        height.set((double) Math.round(el));
        com.sunclient.config.Config.save();
    }

    /** Right mouse in game (Minecraft.startUseItem): a control in the sky uses it, the card itself starts a drag. True = handled. */
    public boolean onRightMouse() {
        Minecraft mc = Minecraft.getInstance();
        if (!on() || !player.on() || mc.gui.screen() != null || mc.level == null) return false;
        net.minecraft.world.entity.Entity view = mc.getCameraEntity();
        if (view == null || !card.visible() || card.blocked(view)) return false;
        float[] p = card.toPanel(view.getViewVector(1f));
        int id = card.hit(p);
        NowPlaying.Track t = NowPlaying.track();
        boolean seek = arrows.is("Seek 10 s");
        switch (id) {
            case SkybeatCard.BODY: card.beginDrag(); return true;
            case SkybeatCard.PREV:
                if (t == null) return true;
                if (seek) NowPlaying.seek(Math.max(0, NowPlaying.position() - 10)); else NowPlaying.previous();
                break;
            case SkybeatCard.PLAY: NowPlaying.togglePlay(); break;
            case SkybeatCard.NEXT:
                if (t == null) return true;
                if (seek) NowPlaying.seek(Math.min(t.duration - 1, NowPlaying.position() + 10)); else NowPlaying.next();
                break;
            case SkybeatCard.BAR:
                if (t != null) NowPlaying.seek(card.barFraction(p) * t.duration);
                break;
            default: return false;
        }
        card.pulse(id);
        return true;
    }

    // ------------------------------------------------------------------ helpers

    static float[] hsb(float h, float s, float b) {
        int c = Color.HSBtoRGB(h - (float) Math.floor(h), clamp(s, 0, 1), clamp(b, 0, 1));
        return new float[]{((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f};
    }

    static float[] toHsb(float[] rgb) {
        return Color.RGBtoHSB(Math.round(clamp(rgb[0], 0, 1) * 255), Math.round(clamp(rgb[1], 0, 1) * 255), Math.round(clamp(rgb[2], 0, 1) * 255), null);
    }

    static float[] accentOf(float[] rgb) {
        float[] p = toHsb(rgb);
        return p[1] < 0.12f ? new float[]{0.95f, 0.95f, 0.97f} : hsb(p[0], clamp(p[1], 0.35f, 0.72f), 1f);
    }

    static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }

    static float[] mix(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    static int argb(float[] rgb, float alpha) { return (Math.round(clamp(alpha, 0, 1) * 255) << 24) | (argb(rgb) & 0xFFFFFF); }

    static int argb(float[] rgb) {
        return 0xFF000000 | (Math.round(clamp(rgb[0], 0, 1) * 255) << 16) | (Math.round(clamp(rgb[1], 0, 1) * 255) << 8) | Math.round(clamp(rgb[2], 0, 1) * 255);
    }
}

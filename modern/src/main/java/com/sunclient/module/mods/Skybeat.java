package com.sunclient.module.mods;

import com.mojang.blaze3d.platform.NativeImage;
import com.sunclient.module.Module;
import com.sunclient.module.Module.Category;
import com.sunclient.module.Setting;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Text;
import com.sunclient.util.NowPlaying;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * Skybeat: whatever Spotify or Apple Music is playing paints the sky and fog with the album cover's colours (or a
 * preset), fading between songs, and the song floats in the sky (cover, title, artist, progress).
 */
public class Skybeat extends Module {
    public final Setting.Choice theme = add(new Setting.Choice("Sky colours", "Album cover",
            "Album cover", "Custom", "Sunset", "Ocean", "Neon", "Sakura", "Midnight", "Vanilla"));
    public final Setting.Num hue = add(new Setting.Num("Custom hue", 265, 0, 360, 5).suffix("°"));
    public final Setting.Num saturation = add(new Setting.Num("Custom saturation", 65, 0, 100, 5).suffix("%"));
    public final Setting.Num strength = add(new Setting.Num("Sky tint", 85, 0, 100, 5).suffix("%"));
    public final Setting.Num transition = add(new Setting.Num("Transition", 4, 1, 10, 0.5).suffix(" s"));
    public final Setting.Bool fog = add(new Setting.Bool("Tint fog", true));
    public final Setting.Bool player = add(new Setting.Bool("Sky player", true));
    public final Setting.Choice position = add(new Setting.Choice("Position", "Overhead", "Overhead", "Fixed"));
    public final Setting.Num azimuth = add(new Setting.Num("Direction", 0, 0, 359, 1).suffix("°"));
    public final Setting.Num height = add(new Setting.Num("Elevation", 60, 10, 90, 1).suffix("°"));
    public final Setting.Num size = add(new Setting.Num("Size", 100, 50, 160, 5).suffix("%"));

    private static final String[] PRESET_NAMES = {"Sunset", "Ocean", "Neon", "Sakura", "Midnight"};
    private static final float[][][] PRESETS = {
            {{0.38f, 0.26f, 0.64f}, {1.00f, 0.55f, 0.34f}, {0.95f, 0.36f, 0.52f}, {1.00f, 0.80f, 0.45f}},
            {{0.10f, 0.42f, 0.80f}, {0.36f, 0.84f, 0.88f}, {0.12f, 0.62f, 0.66f}, {0.62f, 0.78f, 1.00f}},
            {{0.16f, 0.10f, 0.42f}, {1.00f, 0.22f, 0.70f}, {0.18f, 0.90f, 1.00f}, {0.60f, 0.30f, 1.00f}},
            {{0.94f, 0.60f, 0.76f}, {1.00f, 0.86f, 0.90f}, {0.80f, 0.50f, 0.86f}, {1.00f, 0.72f, 0.62f}},
            {{0.06f, 0.07f, 0.22f}, {0.30f, 0.22f, 0.55f}, {0.12f, 0.28f, 0.52f}, {0.50f, 0.32f, 0.62f}},
    };
    private static final Identifier ART = Identifier.fromNamespaceAndPath("sunclient", "skybeat_art");

    private final float[][] colors = new float[4][3];
    private final float[] horizon = new float[3], accent = {1, 1, 1};
    private float amount;
    private long lastFrame;
    private float[][] album;
    private int artVersion = -1, texVersion = -1;
    private boolean hasArt;

    public Skybeat() { super("skybeat", "Skybeat", "Album cover paints the sky", Category.VISUAL, false); }

    @Override protected void onEnable() { NowPlaying.start(); }
    @Override protected void onDisable() { NowPlaying.stop(); amount = 0; }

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

    private float tint() { return on() ? amount * strength.get().floatValue() / 100f : 0f; }

    /** Sky colour (0..1 RGB, changed in place): the dome and what fog mixes in. */
    public void sky(float[] rgb) {
        if (!on()) return;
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

    /** Drawn with the HUD at the projected sky direction. */
    public void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!on() || !player.on() || mc.level == null || mc.options.hideGui) return;
        NowPlaying.Track t = NowPlaying.track();
        if (t == null || t.title.isEmpty()) return;
        RenderUtil.G = g;
        net.minecraft.client.Camera cam = mc.gameRenderer.getMainCamera();
        net.minecraft.world.phys.Vec3 cp = cam.position();
        double az = Math.toRadians(position.is("Fixed") ? azimuth.get() : 0), el = Math.toRadians(position.is("Fixed") ? height.get() : 90);
        double dx = -Math.sin(az) * Math.cos(el), dy = Math.sin(el), dz = Math.cos(az) * Math.cos(el);
        org.joml.Vector3fc fwd = cam.forwardVector();
        float facing = (float) (dx * fwd.x() + dy * fwd.y() + dz * fwd.z());
        if (facing < 0.35f) return;
        net.minecraft.world.phys.Vec3 at = cp.add(dx * 100, dy * 100, dz * 100);
        net.minecraft.world.phys.Vec3 ndc = mc.gameRenderer.projectPointToScreen(at);
        float W = g.guiWidth(), H = g.guiHeight();
        float sx = (float) (ndc.x + 1) / 2f * W, sy = (float) (1 - ndc.y) / 2f * H;
        float alpha = clamp((facing - 0.35f) / 0.25f, 0, 1);
        float sc = size.get().floatValue() / 100f;
        float w = 170 * sc, h = 54 * sc, x = sx - w / 2, y = sy - h / 2;
        int a8 = Math.round(alpha * 255);
        RenderUtil.roundedRect(x, y, w, h, 10 * sc, (Math.round(alpha * 0xA0) << 24) | 0x0E1020);
        float art = h - 12 * sc;
        drawArt(g, x + 6 * sc, y + 6 * sc, art, a8);
        float tx = x + 12 * sc + art, maxW = x + w - 8 * sc - tx;
        int ink = (a8 << 24) | 0xFFFFFF, soft = (Math.round(alpha * 0xC0) << 24) | 0xFFFFFF;
        Text.draw(Text.trim(t.title, maxW, 8 * sc, Text.BOLD), tx, y + 8 * sc, 8 * sc, Text.BOLD, ink);
        Text.draw(Text.trim(t.artist, maxW, 7 * sc, Text.MEDIUM), tx, y + 20 * sc, 7 * sc, Text.MEDIUM, soft);
        double pos = NowPlaying.position();
        float frac = t.duration > 0 ? (float) Math.min(1, pos / t.duration) : 0;
        float by = y + h - 12 * sc;
        RenderUtil.roundedRect(tx, by, maxW, 2 * sc, sc, (Math.round(alpha * 0x40) << 24) | 0xFFFFFF);
        RenderUtil.roundedRect(tx, by, maxW * frac, 2 * sc, sc, (a8 << 24) | (argb(accent) & 0xFFFFFF));
        Text.draw(t.playing() ? "Playing" : "Paused", tx, by - 9 * sc, 6 * sc, Text.REGULAR, soft);
    }

    private void drawArt(GuiGraphics g, float x, float y, float s, int a8) {
        if (NowPlaying.artVersion() != texVersion) {
            texVersion = NowPlaying.artVersion();
            BufferedImage b = NowPlaying.art();
            hasArt = false;
            if (b != null) {
                NativeImage img = new NativeImage(b.getWidth(), b.getHeight(), false);
                for (int py = 0; py < b.getHeight(); py++) for (int px = 0; px < b.getWidth(); px++) img.setPixel(px, py, b.getRGB(px, py) | 0xFF000000);
                Minecraft.getInstance().getTextureManager().register(ART, new DynamicTexture(() -> "Sun Client sky art", img));
                hasArt = true;
            }
        }
        if (!hasArt) { RenderUtil.roundedRect(x, y, s, s, 4, (a8 / 5 << 24) | 0xFFFFFF); return; }
        int is = Math.round(s);
        g.blit(RenderPipelines.GUI_TEXTURED, ART, Math.round(x), Math.round(y), 0, 0, is, is, is, is, (a8 << 24) | 0xFFFFFF);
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

    static int argb(float[] rgb) {
        return 0xFF000000 | (Math.round(clamp(rgb[0], 0, 1) * 255) << 16) | (Math.round(clamp(rgb[1], 0, 1) * 255) << 8) | Math.round(clamp(rgb[2], 0, 1) * 255);
    }
}

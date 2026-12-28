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
 * Skybeat: whatever Spotify, Apple Music, YouTube Music or Amazon Music is playing paints the sky and fog with the album cover's colours (or a
 * preset) in one of several patterns ({@link SkybeatDome}), fading between songs, and the song floats in the sky
 * with its controls ({@link SkybeatCard}): right-click a button to use it, right-click and hold the card to move it.
 */
public class Skybeat extends Module {
    public final Setting.Choice theme = add(new Setting.Choice("Sky colours", "Album cover",
            "Album cover", "Custom", "Sunset", "Ocean", "Neon", "Sakura", "Midnight", "Vanilla"));
    public final Setting.Num hue = add(new Setting.Num("Custom hue", 265, 0, 360, 5).suffix("°"));
    public final Setting.Num saturation = add(new Setting.Num("Custom saturation", 65, 0, 100, 5).suffix("%"));
    public final Setting.Choice style = add(new Setting.Choice("Sky style", "Rays", "Rays", "Aurora", "Nebula", "Waves", "Swirl", "Gradient", "Plain"));
    public final Setting.Bool motion = add(new Setting.Bool("Sky motion", true));
    public final Setting.Num strength = add(new Setting.Num("Sky tint", 85, 0, 100, 5).suffix("%"));
    public final Setting.Num transition = add(new Setting.Num("Transition", 4, 1, 10, 0.5).suffix(" s"));
    public final Setting.Bool fog = add(new Setting.Bool("Tint fog", true));
    public final Setting.Bool noClouds = add(new Setting.Bool("Hide clouds", true));
    public final Setting.Bool player = add(new Setting.Bool("Sky player", true));
    public final Setting.Choice position = add(new Setting.Choice("Position", "Overhead", "Overhead", "Fixed"));
    public final Setting.Num azimuth = add(new Setting.Num("Direction", 0, 0, 359, 1).suffix("°"));
    public final Setting.Num height = add(new Setting.Num("Elevation", 90, 10, 90, 1).suffix("°"));
    public final Setting.Num size = add(new Setting.Num("Size", 100, 25, 300, 5).suffix("%"));
    public final Setting.Choice arrows = add(new Setting.Choice("Arrow buttons", "Skip track", "Skip track", "Seek 10 s"));
    public final Setting.Bool vinyl = add(new Setting.Bool("Vinyl disc", false));
    /** The song, progress bar and buttons slide out of the cover (or the sun) when you look at it. */
    public final Setting.Choice folds = add(new Setting.Choice("Song and progress bar", "When you look", "When you look", "Always"));
    /** The lyrics hang on the player, or on the sun with the Rays sky, and move with it. */
    public final Setting.Bool joined = add(new Setting.Bool("Lyrics stay with the player / sun", false));
    public final Setting.Num across = add(new Setting.Num("Lyrics to the side of it", 0, -90, 90, 1).suffix("°"));
    public final Setting.Num up = add(new Setting.Num("Lyrics above it", -25, -90, 90, 1).suffix("°"));

    // the sun, record and beams move to the music (Beats)
    public final Setting.Bool beat = add(new Setting.Bool("Move to the beat", false));
    public final Setting.Num pop = add(new Setting.Num("Pop on beats", 100, 0, 200, 10).suffix("%"));
    public final Setting.Num bass = add(new Setting.Num("Bass", 100, 0, 200, 10).suffix("%"));

    // lyrics standing in the world (SkybeatLyrics)
    public final Setting.Bool lyrics = add(new Setting.Bool("Lyrics", true));
    public final Setting.Bool cleanWords = add(new Setting.Bool("Hide swear words", true));
    { cleanWords.when(() -> lyrics.on()); }
    public final Setting.Choice font = add(new Setting.Choice("Lyrics font", "Minecraft", "Minecraft", "Inter", "Inter Bold", "Sora", "Match album cover"));
    { font.when(() -> lyrics.on()); }
    public final Setting.Num textSize = add(new Setting.Num("Lyrics size", 65, 25, 400, 5).suffix("%"));
    { textSize.when(() -> lyrics.on()); }
    public final Setting.Num distance = add(new Setting.Num("Lyrics distance", 24, 3, 100, 1).suffix(" blocks"));
    { distance.when(() -> lyrics.on()); }
    public final Setting.Choice place = add(new Setting.Choice("Lyrics place", "Each line", "Each line", "Follow me", "View", "Fixed"));
    { place.when(() -> lyrics.on() && !joined.on()); }
    public final Setting.Choice side = add(new Setting.Choice("Side", "Random", "Random", "Left", "Right", "Taking turns", "Centre"));
    { side.when(() -> lyrics.on() && !joined.on() && place.is("Each line")); }
    public final Setting.Num sideAngle = add(new Setting.Num("How far to the side", 22, 5, 60, 1).suffix("°"));
    { sideAngle.when(() -> lyrics.on() && !joined.on() && place.is("Each line") && !side.is("Centre")); }
    public final Setting.Bool walks = add(new Setting.Bool("Moves with you when you walk", true));
    { walks.when(() -> lyrics.on() && !joined.on() && place.is("Each line")); }
    public final Setting.Num textAzimuth = add(new Setting.Num("Lyrics direction", 0, 0, 359, 1).suffix("°"));
    { textAzimuth.when(() -> lyrics.on() && !joined.on() && place.is("Fixed")); }
    public final Setting.Num textHeight = add(new Setting.Num("Lyrics height", 6, -60, 80, 1).suffix("°"));
    { textHeight.when(() -> lyrics.on() && !joined.on()); }
    public final Setting.Choice inside = add(new Setting.Choice("Inside blocks", "Inverted", "Inverted", "Negative", "Dimmed", "Normal", "Hidden"));
    { inside.when(() -> lyrics.on()); }
    public final Setting.Choice highlight = add(new Setting.Choice("Highlight", "Letter by letter", "Letter by letter", "Word by word", "Whole line", "Off"));
    { highlight.when(() -> lyrics.on()); }
    public final Setting.Num emphasis = add(new Setting.Num("Emphasis on held words", 100, 0, 200, 10).suffix("%"));
    { emphasis.when(() -> lyrics.on()); }
    public final Setting.Num lift = add(new Setting.Num("Letters rise", 50, 0, 200, 10).suffix("%"));
    { lift.when(() -> lyrics.on()); }
    public final Setting.Choice entrance = add(new Setting.Choice("Entrance", "Rise", "Rise", "Fade", "Pop", "Typewriter", "None"));
    { entrance.when(() -> lyrics.on()); }
    public final Setting.Num wave = add(new Setting.Num("Wave", 0, 0, 100, 5).suffix("%"));
    { wave.when(() -> lyrics.on()); }
    public final Setting.Num before = add(new Setting.Num("Lines before", 0, 0, 2, 1));
    { before.when(() -> lyrics.on()); }
    public final Setting.Num after = add(new Setting.Num("Lines after", 0, 0, 2, 1));
    { after.when(() -> lyrics.on()); }
    public final Setting.Bool dots = add(new Setting.Bool("Dots in breaks", true));
    { dots.when(() -> lyrics.on()); }
    public final Setting.Choice textColours = add(new Setting.Choice("Lyrics colours", "Custom", "Custom", "Album cover", "Rainbow"));
    { textColours.when(() -> lyrics.on()); }
    public final Setting.Color sung = add(new Setting.Color("Sung colour", 0xFFFFF0D8));
    { sung.when(() -> lyrics.on() && textColours.is("Custom")); }
    public final Setting.Color waitingColour = add(new Setting.Color("Waiting colour", 0xFFFFF0D8));
    { waitingColour.when(() -> lyrics.on() && textColours.is("Custom")); }
    public final Setting.Num waiting = add(new Setting.Num("Waiting opacity", 35, 0, 100, 5).suffix("%"));
    { waiting.when(() -> lyrics.on()); }
    public final Setting.Choice gradient = add(new Setting.Choice("Gradient", "Off", "Off", "Down", "Across", "Moving"));
    { gradient.when(() -> lyrics.on()); }
    public final Setting.Color gradientColour = add(new Setting.Color("Gradient colour", 0xFFFF9A5C));
    { gradientColour.when(() -> lyrics.on() && !gradient.is("Off") && textColours.is("Custom")); }
    public final Setting.Num glow = add(new Setting.Num("Glow", 60, 0, 100, 5).suffix("%"));
    { glow.when(() -> lyrics.on()); }
    public final Setting.Num glowSize = add(new Setting.Num("Glow size", 40, 0, 100, 5).suffix("%"));
    { glowSize.when(() -> lyrics.on() && glow.get() > 0); }
    public final Setting.Bool ownGlow = add(new Setting.Bool("Glow in its own colour", false));
    { ownGlow.when(() -> lyrics.on() && glow.get() > 0); }
    public final Setting.Color glowColour = add(new Setting.Color("Glow colour", 0xFFFFE2B0));
    { glowColour.when(() -> lyrics.on() && glow.get() > 0 && ownGlow.on()); }
    public final Setting.Num shadow = add(new Setting.Num("Shadow", 40, 0, 100, 5).suffix("%"));
    { shadow.when(() -> lyrics.on()); }
    public final Setting.Num shadowDistance = add(new Setting.Num("Shadow distance", 30, 0, 100, 5).suffix("%"));
    { shadowDistance.when(() -> lyrics.on() && shadow.get() > 0); }
    public final Setting.Num shadowBlur = add(new Setting.Num("Shadow blur", 40, 0, 100, 5).suffix("%"));
    { shadowBlur.when(() -> lyrics.on() && shadow.get() > 0); }
    public final Setting.Color shadowColour = add(new Setting.Color("Shadow colour", 0xFF000000));
    { shadowColour.when(() -> lyrics.on() && shadow.get() > 0); }
    public final Setting.Num outline = add(new Setting.Num("Outline", 0, 0, 100, 5).suffix("%"));
    { outline.when(() -> lyrics.on()); }
    public final Setting.Color outlineColour = add(new Setting.Color("Outline colour", 0xFF000000));
    { outlineColour.when(() -> lyrics.on() && outline.get() > 0); }
    public final Setting.Num panel = add(new Setting.Num("Panel", 0, 0, 100, 5).suffix("%"));
    { panel.when(() -> lyrics.on()); }
    public final Setting.Color panelColour = add(new Setting.Color("Panel colour", 0xFF000000));
    { panelColour.when(() -> lyrics.on() && panel.get() > 0); }
    public final Setting.Num opacity = add(new Setting.Num("Lyrics opacity", 100, 10, 100, 5).suffix("%"));
    { opacity.when(() -> lyrics.on()); }
    public final Setting.Choice align = add(new Setting.Choice("Text align", "Left", "Left", "Centre", "Right"));
    { align.when(() -> lyrics.on()); }
    public final Setting.Num lineWidth = add(new Setting.Num("Line width", 70, 20, 100, 5).suffix("%"));
    { lineWidth.when(() -> lyrics.on()); }
    public final Setting.Num letterSpacing = add(new Setting.Num("Letter spacing", 0, -20, 100, 5).suffix("%"));
    { letterSpacing.when(() -> lyrics.on()); }
    public final Setting.Num lineSpacing = add(new Setting.Num("Line spacing", 25, 0, 100, 5).suffix("%"));
    { lineSpacing.when(() -> lyrics.on()); }
    public final Setting.Bool capitals = add(new Setting.Bool("Capitals", false));
    { capitals.when(() -> lyrics.on()); }
    public final Setting.Num timing = add(new Setting.Num("Lyrics timing", 0, -3, 3, 0.1).suffix(" s"));
    { timing.when(() -> lyrics.on()); }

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
    public final SkybeatLyrics words = new SkybeatLyrics(this);
    private com.sunclient.hooks.SkyGpu domeGpu, cardGpu, raysGpu;
    private final com.sunclient.sky.SunRays rays = new com.sunclient.sky.SunRays();
    private float amount;
    private long lastFrame;
    private float[][] album;
    private int artVersion = -1;

    public Skybeat() { super("skybeat", "Skybeat", "Album cover paints the sky", Category.VISUAL, false);
        section(null, null, theme, hue, saturation, style, motion, strength, transition, fog, noClouds, joined);
        section("Sky player", player, folds, size, position, azimuth, height, arrows, vinyl);
        section("Beat", beat, pop, bass).note(() -> beat.on() ? com.sunclient.sky.Beats.status : "Listens to the music on this computer. Nothing is saved or sent.");
        section("Lyrics", lyrics, cleanWords, highlight, font, textSize, opacity, before, after, timing).note(() -> com.sunclient.lyrics.Lyrics.status);
        section("Lyrics position", null, joined, across, up, place, side, sideAngle, walks, distance, textAzimuth, textHeight, inside).when(() -> lyrics.on());
        section("Lyrics animation", null, entrance, emphasis, lift, wave, dots).when(() -> lyrics.on());
        section("Lyrics colours", null, textColours, sung, waitingColour, waiting, gradient, gradientColour).when(() -> lyrics.on());
        section("Lyrics glow and shadow", null, glow, glowSize, ownGlow, glowColour, shadow, shadowDistance, shadowBlur, shadowColour,
                outline, outlineColour, panel, panelColour).when(() -> lyrics.on());
        section("Lyrics layout", null, align, lineWidth, letterSpacing, lineSpacing, capitals).when(() -> lyrics.on());
        // options that would do nothing right now stay hidden
        hue.when(() -> theme.is("Custom"));
        saturation.when(() -> theme.is("Custom"));
        for (Setting<?> s : new Setting<?>[]{style, motion, strength, transition, fog}) s.when(() -> !theme.is("Vanilla"));
        for (Setting<?> s : new Setting<?>[]{size, position, height}) s.when(() -> player.on() || sunSky());
        for (Setting<?> s : new Setting<?>[]{folds, arrows, vinyl}) s.when(() -> player.on());
        azimuth.when(() -> (player.on() || sunSky()) && position.is("Fixed"));
        joined.when(() -> lyrics.on());
        across.when(() -> joined.on());
        up.when(() -> joined.on());
    }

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
        hear();
        if (motion.on()) rays.frame(dt);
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

    private boolean domeWanted, cardWanted, raysWanted;

    /**
     * Before the sky pass: makes the GPU textures and uploads new pixels (26.x won't take uploads while a render
     * pass is open; 1.21.11 calls it from the draw itself).
     */
    public void prepareSky() {
        Minecraft mc = Minecraft.getInstance();
        domeWanted = on() && !style.is("Plain") && tint() > 0.003f && mc.level != null && mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD;
        cardWanted = on() && mc.level != null && card.alpha() >= 0.004f;
        if (domeWanted) {
            dome.wanted();
            if (domeGpu == null) domeGpu = new com.sunclient.hooks.SkyGpu("Sun Skybeat sky", SkybeatDome.TW, SkybeatDome.TH, true, dome.mesh, dome.quads);
            if (dome.fresh) synchronized (dome.pixels) { domeGpu.upload(dome.pixels); dome.fresh = false; }
        }
        raysWanted = domeWanted && sunSky() && card.alpha() >= 0.004f;
        if (raysWanted) {
            beams(rays);
            rays.show(colors, lastLight, card.sunRadius(), card.curEl, -card.curAz);
            if (raysGpu == null) raysGpu = new com.sunclient.hooks.SkyGpu("Sun Skybeat rays", com.sunclient.sky.SunRays.TW, com.sunclient.sky.SunRays.TH, true, rays.mesh, rays.quads);
            if (rays.fresh) synchronized (rays.pixels) { raysGpu.upload(rays.pixels); rays.fresh = false; }
        }
        if (cardWanted) {
            card.wanted();
            if (card.fresh) synchronized (card.lock) {
                if (cardGpu == null || cardGpu.width() != card.tw) {
                    float m = SkybeatCard.M, w = SkybeatCard.W, h = SkybeatCard.H;
                    if (cardGpu != null) cardGpu.close();
                    cardGpu = new com.sunclient.hooks.SkyGpu("Sun Skybeat card", card.tw, card.th, false,
                            new float[]{-m, -m, 0, 0, 0, -m, h + m, 0, 0, 1, w + m, h + m, 0, 1, 1, w + m, -m, 0, 1, 0}, 1);
                }
                cardGpu.uploadRgba(card.pixels);
                card.fresh = false;
            }
        }
    }

    /** In the sky pass, before the sun, moon and stars: the dome. {@code pass} is the version's render pass (or null). */
    public void drawDome(Object pass, org.joml.Matrix4f view) {
        if (pass == null) prepareSky();
        if (domeWanted && domeGpu != null) domeGpu.draw(pass, new org.joml.Matrix4f(view).rotateY((float) Math.toRadians(90)), 1f);
        if (raysWanted && raysGpu != null) raysGpu.draw(pass, new org.joml.Matrix4f(view).rotateY((float) Math.toRadians(-card.curAz))
                .rotateX((float) Math.toRadians(card.curEl)).rotateZ((float) Math.toRadians(-card.curAz)), card.alpha() * Math.min(1, amount));
    }

    /** In the sky pass, after the stars: the player card. */
    public void drawSky(Object pass, org.joml.Matrix4f view) {
        if (pass == null) prepareSky();
        if (!cardWanted || cardGpu == null) return;
        org.joml.Matrix4f at = card.transform(new org.joml.Matrix4f(view));
        // a smaller world (Retina "Menus only") is scaled up first, so the text stays sharp
        if (!com.sunclient.hooks.WorldScale.shaders() && com.sunclient.hooks.WorldTarget.later(cardGpu, at, 3, 1f)) return;
        cardGpu.draw(pass, at, 1f);
    }

    /** Clouds would cover the sky, the player and the sun. A shader pack draws its own sky, so its clouds stay. */
    public boolean hidesClouds() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return on() && noClouds.on() && amount > 0.05f && mc.level != null && mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD && !com.sunclient.hooks.WorldScale.shaders();
    }

    /** The Rays sky: a sun with the cover in it instead of the square cover, and the light comes from it. */
    boolean sunSky() { return style.is("Rays") && !theme.is("Vanilla"); }

    /** True while that sun is up: the game's own one stays away. */
    public boolean ownSun() { return on() && sunSky() && amount > 0.05f; }

    /** Where the lyrics are: "Player" while they hang on the player or the sun. */
    String lyricsPlace() { return joined.on() && (player.on() || sunSky()) ? "Player" : place.get(); }

    /** The lyrics were put down somewhere else. */
    void saveLyrics(float az, float el) {
        if (lyricsPlace().equals("Player")) { across.set((double) Math.round(az)); up.set((double) Math.round(el)); }
        else { textAzimuth.set((double) Math.round(((az % 360) + 360) % 360) % 360); textHeight.set((double) Math.round(el)); }
        com.sunclient.config.Config.save();
    }

    float playerAzimuth() { return card.curAz; }
    float playerElevation() { return card.curEl; }
    float sunSize() { return card.sunRadius(); }

    /** Test only: -Dsun.test.sky="style|direction|elevation|size|vinyl|lyrics place|song and progress bar". */
    public void testSky() {
        String[] p = System.getProperty("sun.test.sky", "").split("\\|");
        if (p.length < 7) return;
        style.set(p[0]); position.set("Fixed"); azimuth.set(Double.parseDouble(p[1])); height.set(Double.parseDouble(p[2])); size.set(Double.parseDouble(p[3]));
        vinyl.set(p[4].equals("true")); joined.set(p[5].equals("Player"));
        if (!joined.on()) place.set(p[5]);
        folds.set(p[6]);
    }

    void savePosition(float az, float el) {
        position.set("Fixed");
        azimuth.set((double) Math.round(((az % 360) + 360) % 360) % 360);
        height.set((double) Math.round(el));
        com.sunclient.config.Config.save();
    }

    /** Right mouse in game (Minecraft.startUseItem): a control in the sky uses it, the card itself starts a drag. True = handled. */
    public boolean onRightMouse() {
        Minecraft mc = Minecraft.getInstance();
        if (!on() || mc.gui.screen() != null || mc.level == null) return false;
        net.minecraft.world.entity.Entity view = mc.getCameraEntity();
        if (view == null) return false;
        float[] p = card.toPanel(view.getViewVector(1f));
        int id = card.visible() && !card.blocked(view) ? card.hit(p) : SkybeatCard.NONE;
        if (id == SkybeatCard.NONE)
            return (mc.hitResult == null || mc.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.MISS) && words.beginDrag();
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

    /** The font that looks most like the lettering on the album cover. */
    private static String coverFont() {
        NowPlaying.Track t = NowPlaying.track();
        return com.sunclient.lyrics.CoverFont.of(NowPlaying.art(), NowPlaying.artVersion(), t == null ? "" : t.title, t == null ? "" : t.artist, t == null ? "" : t.album);
    }

    /** The lyrics' look from the options. */
    com.sunclient.lyrics.LyricsStyle lyricsStyle() {
        com.sunclient.lyrics.LyricsStyle s = new com.sunclient.lyrics.LyricsStyle();
        s.font = font.is("Match album cover") ? coverFont() : font.get(); s.highlight = highlight.get(); s.align = align.get(); s.entrance = entrance.get(); s.gradient = gradient.get();
        s.colours = textColours.get(); s.behind = inside.get(); s.apart = lyricsPlace().equals("Each line");
        s.sung = sung.argb(); s.unsung = waitingColour.argb(); s.second = gradientColour.argb();
        s.glowColour = glowColour.argb(); s.shadowColour = shadowColour.argb(); s.outlineColour = outlineColour.argb(); s.panelColour = panelColour.argb();
        s.ownGlow = ownGlow.on(); s.uppercase = capitals.on(); s.dots = dots.on(); s.clean = cleanWords.on();
        s.opacity = opacity.getFloat() / 100; s.waiting = waiting.getFloat() / 100; s.glow = glow.getFloat() / 100; s.glowSize = glowSize.getFloat() / 100;
        s.shadow = shadow.getFloat() / 100; s.shadowDistance = shadowDistance.getFloat() / 100; s.shadowBlur = shadowBlur.getFloat() / 100;
        s.outline = outline.getFloat() / 100; s.panel = Math.max(panel.getFloat() / 100, words.held()); s.emphasis = emphasis.getFloat() / 100; s.lift = lift.getFloat() / 100;
        s.wave = wave.getFloat() / 100; s.spacing = letterSpacing.getFloat() / 100; s.lineSpacing = lineSpacing.getFloat() / 100; s.width = lineWidth.getFloat() / 100;
        s.before = Math.round(before.getFloat()); s.after = Math.round(after.getFloat());
        s.album = argb(accent, 1); s.album2 = argb(accentOf(colors[1]), 1);
        return s;
    }

    /** Scroll while holding the player in the sky or the lyrics: bigger or smaller. True = handled. */
    public boolean onScroll(double d) {
        if (d != 0 && words.dragging()) { textSize.set(Math.max(25.0, Math.min(400.0, textSize.get() + (d > 0 ? 5 : -5)))); return true; }
        if (d == 0 || !card.dragging()) return false;
        size.set(Math.max(25.0, Math.min(300.0, size.get() + (d > 0 ? 5 : -5))));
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

    // ------------------------------------------------------------------ the beat

    /** Every frame: listens while something on the sky moves to the music. */
    private void hear() {
        if (!beat.on() || !(player.on() || sunSky())) return;
        NowPlaying.Track t = NowPlaying.track();
        com.sunclient.sky.Beats.want(com.sunclient.util.MusicEar.EAR, t == null ? "" : t.app, t != null && t.playing());
    }

    /** How much bigger the sun, record or cover is right now: swells with the bass, pops on a beat. */
    float pulse() {
        if (!beat.on()) return 1;
        return 1 + 0.06f * com.sunclient.sky.Beats.bass() * bass.get().floatValue() / 100f + 0.10f * com.sunclient.sky.Beats.pop() * pop.get().floatValue() / 100f;
    }

    /** The beams follow the same beat. */
    void beams(com.sunclient.sky.SunRays rays) {
        rays.beat(beat.on() && NowPlaying.track() != null && com.sunclient.sky.Beats.live(), Math.min(1, com.sunclient.sky.Beats.bass() * bass.get().floatValue() / 100f),
                Math.min(1, com.sunclient.sky.Beats.pop() * pop.get().floatValue() / 100f), com.sunclient.sky.Beats.count());
    }
}

package com.sunclient.module.mods;

import com.sunclient.SunClient;
import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.ActionSetting;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;
import com.sunclient.module.setting.Setting;
import com.sunclient.util.NowPlaying;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import com.sunclient.event.EntityViewRenderEvent;

import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * Skybeat: whatever Spotify, Apple Music, YouTube Music or Amazon Music is playing, floating in the sky (cover art, song, artist,
 * controls), with the whole sky painted from the album cover's colours in one of several patterns.
 * Colours fade slowly between songs. Right-click a button in the sky to use it; right-click and hold
 * anywhere else on the display to drag it somewhere else in the sky.
 */
public class Skybeat extends Module {
    public static Skybeat INSTANCE;

    public final ModeSetting theme = add(new ModeSetting("Sky colours",
            "Album cover", "Custom", "Sunset", "Ocean", "Neon", "Sakura", "Midnight", "Vanilla"));
    public final ModeSetting style = add(new ModeSetting("Sky style",
            "Rays", "Aurora", "Nebula", "Gradient", "Waves", "Swirl", "Solid"));
    public final BoolSetting motion = add(new BoolSetting("Sky motion", true));
    public final NumberSetting hue = add(new NumberSetting("Custom hue", 265, 0, 360, 5, "°"));
    public final NumberSetting saturation = add(new NumberSetting("Custom saturation", 65, 0, 100, 5, "%"));
    public final NumberSetting strength = add(new NumberSetting("Sky tint", 85, 0, 100, 5, "%"));
    public final NumberSetting transition = add(new NumberSetting("Transition", 4, 1, 10, 0.5, " s"));
    public final BoolSetting noClouds = add(new BoolSetting("Hide clouds", true));
    public final BoolSetting clouds = add(new BoolSetting("Tint clouds", true));
    public final BoolSetting player = add(new BoolSetting("Sky player", true));
    public final ModeSetting position = add(new ModeSetting("Position", "Overhead", "Fixed"));
    public final NumberSetting azimuth = add(new NumberSetting("Direction", 0, 0, 359, 1, "°"));
    public final NumberSetting height = add(new NumberSetting("Elevation", 90, 10, 90, 1, "°"));
    public final NumberSetting size = add(new NumberSetting("Size", 100, 25, 300, 5, "%"));
    public final ModeSetting arrows = add(new ModeSetting("Arrow buttons", "Skip track", "Seek 10 s"));
    public final BoolSetting vinyl = add(new BoolSetting("Vinyl disc", false));
    /** The song, progress bar and buttons slide out of the cover (or the sun) when you look at it. */
    public final ModeSetting folds = add(new ModeSetting("Song and progress bar", "When you look", "Always"));
    /** The lyrics hang on the player, or on the sun with the Rays sky, and move with it. */
    public final BoolSetting joined = add(new BoolSetting("Lyrics stay with the player / sun", false));
    public final NumberSetting across = add(new NumberSetting("Lyrics to the side of it", 0, -90, 90, 1, "°"));
    public final NumberSetting up = add(new NumberSetting("Lyrics above it", -25, -90, 90, 1, "°"));
    public final ActionSetting reset = add(new ActionSetting("Display position", "Reset to overhead", new Runnable() {
        public void run() {
            position.set("Overhead");
            height.set(90.0);
        }
    }));

    // the sun, record and beams move to the music (Beats)
    public final BoolSetting beat = add(new BoolSetting("Move to the beat", false));
    public final NumberSetting pop = add(new NumberSetting("Pop on beats", 100, 0, 200, 10, "%"));
    public final NumberSetting bass = add(new NumberSetting("Bass", 100, 0, 200, 10, "%"));

    // lyrics standing in the world (SkybeatLyrics)
    public final BoolSetting lyrics = add(new BoolSetting("Lyrics", true));
    public final BoolSetting cleanWords = add(new BoolSetting("Hide swear words", true));
    public final ModeSetting font = add(new ModeSetting("Lyrics font", "Minecraft", "Inter", "Inter Bold", "Sora", "Match album cover"));
    public final NumberSetting textSize = add(new NumberSetting("Lyrics size", 65, 25, 400, 5, "%"));
    public final NumberSetting distance = add(new NumberSetting("Lyrics distance", 24, 3, 100, 1, " blocks"));
    public final ModeSetting place = add(new ModeSetting("Lyrics place", "Each line", "Follow me", "View", "Fixed"));
    public final ModeSetting side = add(new ModeSetting("Side", "Random", "Left", "Right", "Taking turns", "Centre"));
    public final NumberSetting sideAngle = add(new NumberSetting("How far to the side", 22, 5, 60, 1, "°"));
    public final BoolSetting walks = add(new BoolSetting("Moves with you when you walk", true));
    public final NumberSetting textAzimuth = add(new NumberSetting("Lyrics direction", 0, 0, 359, 1, "°"));
    public final NumberSetting textHeight = add(new NumberSetting("Lyrics height", 6, -60, 80, 1, "°"));
    public final ModeSetting inside = add(new ModeSetting("Inside blocks", "Inverted", "Negative", "Dimmed", "Normal", "Hidden"));
    public final ModeSetting highlight = add(new ModeSetting("Highlight", "Letter by letter", "Word by word", "Whole line", "Off"));
    public final NumberSetting emphasis = add(new NumberSetting("Emphasis on held words", 100, 0, 200, 10, "%"));
    public final NumberSetting lift = add(new NumberSetting("Letters rise", 50, 0, 200, 10, "%"));
    public final ModeSetting entrance = add(new ModeSetting("Entrance", "Rise", "Fade", "Pop", "Typewriter", "None"));
    public final NumberSetting wave = add(new NumberSetting("Wave", 0, 0, 100, 5, "%"));
    public final NumberSetting before = add(new NumberSetting("Lines before", 0, 0, 2, 1, ""));
    public final NumberSetting after = add(new NumberSetting("Lines after", 0, 0, 2, 1, ""));
    public final BoolSetting dots = add(new BoolSetting("Dots in breaks", true));
    public final ModeSetting textColours = add(new ModeSetting("Lyrics colours", "Custom", "Album cover", "Rainbow"));
    public final com.sunclient.module.setting.ColorSetting sung = add(new com.sunclient.module.setting.ColorSetting("Sung colour", 0xFFFFF0D8));
    public final com.sunclient.module.setting.ColorSetting waitingColour = add(new com.sunclient.module.setting.ColorSetting("Waiting colour", 0xFFFFF0D8));
    public final NumberSetting waiting = add(new NumberSetting("Waiting opacity", 35, 0, 100, 5, "%"));
    public final ModeSetting gradient = add(new ModeSetting("Gradient", "Off", "Down", "Across", "Moving"));
    public final com.sunclient.module.setting.ColorSetting gradientColour = add(new com.sunclient.module.setting.ColorSetting("Gradient colour", 0xFFFF9A5C));
    public final NumberSetting glow = add(new NumberSetting("Glow", 60, 0, 100, 5, "%"));
    public final NumberSetting glowSize = add(new NumberSetting("Glow size", 40, 0, 100, 5, "%"));
    public final BoolSetting ownGlow = add(new BoolSetting("Glow in its own colour", false));
    public final com.sunclient.module.setting.ColorSetting glowColour = add(new com.sunclient.module.setting.ColorSetting("Glow colour", 0xFFFFE2B0));
    public final NumberSetting shadow = add(new NumberSetting("Shadow", 40, 0, 100, 5, "%"));
    public final NumberSetting shadowDistance = add(new NumberSetting("Shadow distance", 30, 0, 100, 5, "%"));
    public final NumberSetting shadowBlur = add(new NumberSetting("Shadow blur", 40, 0, 100, 5, "%"));
    public final com.sunclient.module.setting.ColorSetting shadowColour = add(new com.sunclient.module.setting.ColorSetting("Shadow colour", 0xFF000000));
    public final NumberSetting outline = add(new NumberSetting("Outline", 0, 0, 100, 5, "%"));
    public final com.sunclient.module.setting.ColorSetting outlineColour = add(new com.sunclient.module.setting.ColorSetting("Outline colour", 0xFF000000));
    public final NumberSetting panel = add(new NumberSetting("Panel", 0, 0, 100, 5, "%"));
    public final com.sunclient.module.setting.ColorSetting panelColour = add(new com.sunclient.module.setting.ColorSetting("Panel colour", 0xFF000000));
    public final NumberSetting opacity = add(new NumberSetting("Lyrics opacity", 100, 10, 100, 5, "%"));
    public final ModeSetting align = add(new ModeSetting("Text align", "Left", "Centre", "Right"));
    public final NumberSetting lineWidth = add(new NumberSetting("Line width", 70, 20, 100, 5, "%"));
    public final NumberSetting letterSpacing = add(new NumberSetting("Letter spacing", 0, -20, 100, 5, "%"));
    public final NumberSetting lineSpacing = add(new NumberSetting("Line spacing", 25, 0, 100, 5, "%"));
    public final BoolSetting capitals = add(new BoolSetting("Capitals", false));
    public final NumberSetting timing = add(new NumberSetting("Lyrics timing", 0, -3, 3, 0.1, " s"));
    public final ActionSetting lyricsFolder = add(new ActionSetting("Your own lyrics (.ttml, .lrc)", "Open folder", new Runnable() {
        public void run() { java.io.File f = SkybeatLyrics.folder(); f.mkdirs(); com.sunclient.util.OS.openFolder(f); }
    }));

    // presets: four colours each (main sky colour first), 0..1 RGB
    private static final String[] PRESET_NAMES = {"Sunset", "Ocean", "Neon", "Sakura", "Midnight"};
    private static final float[][][] PRESETS = {
            {{0.38f, 0.26f, 0.64f}, {1.00f, 0.55f, 0.34f}, {0.95f, 0.36f, 0.52f}, {1.00f, 0.80f, 0.45f}},
            {{0.10f, 0.42f, 0.80f}, {0.36f, 0.84f, 0.88f}, {0.12f, 0.62f, 0.66f}, {0.62f, 0.78f, 1.00f}},
            {{0.16f, 0.10f, 0.42f}, {1.00f, 0.22f, 0.70f}, {0.18f, 0.90f, 1.00f}, {0.60f, 0.30f, 1.00f}},
            {{0.94f, 0.60f, 0.76f}, {1.00f, 0.86f, 0.90f}, {0.80f, 0.50f, 0.86f}, {1.00f, 0.72f, 0.62f}},
            {{0.06f, 0.07f, 0.22f}, {0.30f, 0.22f, 0.55f}, {0.12f, 0.28f, 0.52f}, {0.50f, 0.32f, 0.62f}},
    };

    final SkybeatStage stage = new SkybeatStage(this);
    final SkybeatSky dome = new SkybeatSky(this);
    private final SkybeatLyrics words = new SkybeatLyrics(this);

    // colours on screen right now; they ease toward the target palette
    final float[][] colors = new float[4][3];
    final float[] horizon = new float[3];
    final float[] accent = {1f, 1f, 1f};
    float amount;                        // 0 = vanilla sky, 1 = themed
    private long lastFrame;
    float lastLight = 1f;                // vanilla sky brightness (day / night / rain), 0..1

    private float[][] album;             // album palette (4 colours) or null
    private float[] albumAccent;
    private int artVersion = -1;

    /** Looking at open sky (no block in the way), refreshed every tick. */
    boolean skyInView;

    public Skybeat() {
        super("Skybeat", "Album cover paints the sky", Category.MODS, true);
        com.sunclient.event.EventBus.register(this);          // draws the lyrics
        section(null, null, theme, hue, saturation, style, motion, strength, transition, noClouds, clouds, joined);
        section("Sky player", player, folds, size, position, azimuth, height, arrows, vinyl, reset);
        section("Beat", beat, pop, bass).note(() -> beat.on() ? com.sunclient.sky.Beats.status : "Listens to the music on this computer. Nothing is saved or sent.");
        section("Lyrics", lyrics, cleanWords, highlight, font, textSize, opacity, before, after, timing, lyricsFolder).note(() -> com.sunclient.lyrics.Lyrics.status);
        section("Lyrics position", null, joined, across, up, place, side, sideAngle, walks, distance, textAzimuth, textHeight, inside).when(() -> lyrics.on());
        section("Lyrics animation", null, entrance, emphasis, lift, wave, dots).when(() -> lyrics.on());
        section("Lyrics colours", null, textColours, sung, waitingColour, waiting, gradient, gradientColour).when(() -> lyrics.on());
        section("Lyrics glow and shadow", null, glow, glowSize, ownGlow, glowColour, shadow, shadowDistance, shadowBlur, shadowColour,
                outline, outlineColour, panel, panelColour).when(() -> lyrics.on());
        section("Lyrics layout", null, align, lineWidth, letterSpacing, lineSpacing, capitals).when(() -> lyrics.on());
        // options that would do nothing right now stay hidden
        hue.when(() -> theme.is("Custom"));
        saturation.when(() -> theme.is("Custom"));
        for (Setting<?> s : new Setting<?>[]{style, motion, strength, transition}) s.when(() -> !theme.is("Vanilla"));
        clouds.when(() -> !theme.is("Vanilla") && !noClouds.on());
        for (Setting<?> s : new Setting<?>[]{size, position, height, reset}) s.when(() -> player.on() || sunSky());
        for (Setting<?> s : new Setting<?>[]{folds, arrows, vinyl}) s.when(() -> player.on());
        azimuth.when(() -> (player.on() || sunSky()) && position.is("Fixed"));
        joined.when(() -> lyrics.on());
        across.when(() -> joined.on());
        up.when(() -> joined.on());
        place.when(() -> !joined.on());
        textHeight.when(() -> !joined.on());
        for (Setting<?> s : new Setting<?>[]{cleanWords, highlight, font, textSize, opacity, before, after, timing, lyricsFolder}) s.when(() -> lyrics.on());
        textAzimuth.when(() -> !joined.on() && place.is("Fixed"));
        side.when(() -> !joined.on() && place.is("Each line"));
        sideAngle.when(() -> !joined.on() && place.is("Each line") && !side.is("Centre"));
        walks.when(() -> !joined.on() && place.is("Each line"));
        sung.when(() -> textColours.is("Custom"));
        waitingColour.when(() -> textColours.is("Custom"));
        gradientColour.when(() -> !gradient.is("Off") && textColours.is("Custom"));
        glowSize.when(() -> glow.getFloat() > 0);
        ownGlow.when(() -> glow.getFloat() > 0);
        glowColour.when(() -> glow.getFloat() > 0 && ownGlow.on());
        shadowDistance.when(() -> shadow.getFloat() > 0);
        shadowBlur.when(() -> shadow.getFloat() > 0);
        shadowColour.when(() -> shadow.getFloat() > 0);
        outlineColour.when(() -> outline.getFloat() > 0);
        panelColour.when(() -> panel.getFloat() > 0);
        INSTANCE = this;
    }

    @Override
    protected void onEnable() { NowPlaying.start(); }

    @Override
    protected void onDisable() {
        NowPlaying.stop();
        amount = 0;
        stage.reset();
    }

    @Override
    public void onTick() {
        skyInView = mc.theWorld != null && mc.getRenderViewEntity() != null && !blocked(mc.getRenderViewEntity());
    }

    private boolean blocked(Entity e) {
        Vec3 eyes = e.getPositionEyes(1f), look = e.getLook(1f);
        Vec3 end = eyes.addVector(look.xCoord * 160, look.yCoord * 160, look.zCoord * 160);
        return mc.theWorld.rayTraceBlocks(eyes, end, false, true, false) != null;
    }

    /** The Rays sky: a sun with the cover in it instead of the square cover, and the light comes from it. */
    boolean sunSky() { return style.is("Rays") && !theme.is("Vanilla"); }

    /** True while that sun is up: the game's own one stays away. */
    public boolean ownSun() { return isEnabled() && sunSky() && amount > 0.05f; }

    /** Where the lyrics are: "Player" while they hang on the player or the sun. */
    String lyricsPlace() { return joined.on() && (player.on() || sunSky()) ? "Player" : place.get(); }

    /** The lyrics were put down somewhere else. */
    void saveLyrics(float az, float el) {
        if (lyricsPlace().equals("Player")) { across.set((double) Math.round(az)); up.set((double) Math.round(el)); }
        else { textAzimuth.set((double) Math.round(((az % 360) + 360) % 360) % 360); textHeight.set((double) Math.round(el)); }
        SunClient.config.save(SunClient.modules);
    }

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
        SunClient.config.save(SunClient.modules);
    }

    // ------------------------------------------------------------------ per frame

    /** Once per frame, before the world renders: eases colours and animations. */
    public void frame() {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0 : Math.min(0.25f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        if (!isEnabled()) return;

        if (NowPlaying.artVersion() != artVersion) {
            artVersion = NowPlaying.artVersion();
            BufferedImage art = NowPlaying.art();
            if (art != null) stage.setArt(art);   // calls usePalette with the cover's colours
        }

        float[][] target = target();
        float k = 1f - (float) Math.exp(-dt / (transition.getFloat() / 3f));
        if (target != null) {
            boolean snap = amount < 0.002f;      // coming from the vanilla sky: start at the new colours
            for (int i = 0; i < 4; i++) {
                if (snap) System.arraycopy(target[i], 0, colors[i], 0, 3);
                else ease(colors[i], target[i], k);
            }
            amount += (1f - amount) * k;
        } else {
            amount += (0f - amount) * k;
        }
        float[] h = mix(mix(colors[0], colors[1], 0.45f), new float[]{1f, 1f, 1f}, 0.18f);
        System.arraycopy(h, 0, horizon, 0, 3);

        float[] acc = albumAccent != null && NowPlaying.track() != null ? albumAccent
                : target != null ? accentOf(mix(target[0], target[1], 0.3f)) : new float[]{1f, 1f, 1f};
        ease(accent, acc, k);
        hear();
        dome.frame(dt);
        stage.frame(dt);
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
        return 1 + 0.06f * com.sunclient.sky.Beats.bass() * bass.getFloat() / 100f + 0.10f * com.sunclient.sky.Beats.pop() * pop.getFloat() / 100f;
    }

    /** The beams follow the same beat. */
    void beams(com.sunclient.sky.SunRays rays) {
        rays.beat(beat.on() && NowPlaying.track() != null && com.sunclient.sky.Beats.live(), Math.min(1, com.sunclient.sky.Beats.bass() * bass.getFloat() / 100f),
                Math.min(1, com.sunclient.sky.Beats.pop() * pop.getFloat() / 100f), com.sunclient.sky.Beats.count());
    }

    /** The four sky colours the settings ask for now, or null for the vanilla sky. */
    private float[][] target() {
        if (theme.is("Vanilla")) return null;
        if (theme.is("Album cover")) return NowPlaying.track() == null ? null : album;
        if (theme.is("Custom")) {
            float h = hue.getFloat() / 360f, s = saturation.getFloat() / 100f;
            return new float[][]{hsb(h, s, 0.82f), hsb(h + 0.08f, s * 0.8f, 0.95f),
                    hsb(h - 0.07f, s, 0.62f), hsb(h + 0.02f, s * 0.45f, 1f)};
        }
        for (int i = 0; i < PRESET_NAMES.length; i++) if (theme.is(PRESET_NAMES[i])) return PRESETS[i];
        return null;
    }

    /** From the stage: the cover's main colour plus up to three other distinct colours (0..1 RGB). */
    void usePalette(float[] primary, float[][] others) {
        float[] p = toHsb(primary);
        float s = Math.min(p[1], 0.8f);
        float v = s < 0.15f ? clamp(p[2], 0.4f, 0.72f) : clamp(p[2], 0.48f, 0.9f);
        float[][] pal = new float[4][];
        pal[0] = hsb(p[0], s, v);
        // synthesised companions for covers with only one colour: lighter, deeper, paler
        float[][] fill = {hsb(p[0] + 0.07f, s * 0.8f, Math.min(1f, v + 0.15f)),
                hsb(p[0] - 0.06f, s, v * 0.7f), hsb(p[0], s * 0.45f, Math.min(1f, v + 0.28f))};
        for (int i = 0; i < 3; i++) {
            if (others != null && i < others.length && others[i] != null) {
                float[] o = toHsb(others[i]);
                pal[i + 1] = hsb(o[0], Math.min(o[1], 0.85f), clamp(o[2], 0.5f, 0.97f));
            } else {
                pal[i + 1] = fill[i];
            }
        }
        album = pal;
        albumAccent = accentOf(primary);
    }

    // ------------------------------------------------------------------ tinting (called from mixins / events)

    float tint() { return isEnabled() ? amount * strength.getFloat() / 100f : 0f; }

    /** World.getSkyColor: the vanilla dome under ours, and what fog mixes in. */
    public static Vec3 skyColor(Vec3 c) {
        Skybeat s = INSTANCE;
        if (s == null) return c;
        s.lastLight = clamp((float) Math.max(c.xCoord, Math.max(c.yCoord, c.zCoord)), 0f, 1f);
        float k = s.tint();
        return k <= 0.001f ? c : blend(c, s.colors[0], k, 0.08f);
    }

    /** Clouds would cover the sky, the player and the sun. */
    public static boolean hidesClouds() {
        Skybeat s = INSTANCE;
        return s != null && s.isEnabled() && s.noClouds.on() && s.amount > 0.05f && s.mc.theWorld != null && s.mc.theWorld.provider.isSurfaceWorld();
    }

    /** World.getCloudColour: a softer tint so clouds stay cloud-coloured. */
    public static Vec3 cloudColor(Vec3 c) {
        Skybeat s = INSTANCE;
        if (s == null || !s.clouds.on()) return c;
        float k = s.tint() * 0.4f;
        return k <= 0.001f ? c : blend(c, mix(s.horizon, new float[]{1f, 1f, 1f}, 0.45f), k, 0.1f);
    }

    /** Fog colour: the horizon and distant terrain. Not under water / lava, blind, or outside the overworld. */
    public static void fogColor(EntityViewRenderEvent.FogColors e) {
        Skybeat s = INSTANCE;
        if (s == null || s.mc.theWorld == null || !s.mc.theWorld.provider.isSurfaceWorld()) return;
        float k = s.tint();
        if (k <= 0.001f) return;
        if (e.block != null && e.block.getMaterial() != Material.air) return;
        if (e.entity instanceof EntityLivingBase && ((EntityLivingBase) e.entity).isPotionActive(Potion.blindness)) return;
        Vec3 out = blend(new Vec3(e.red, e.green, e.blue), s.horizon, k, 0.06f);
        e.red = (float) out.xCoord;
        e.green = (float) out.yCoord;
        e.blue = (float) out.zCoord;
    }

    private static Vec3 blend(Vec3 c, float[] t, float k, float floor) {
        float light = (float) Math.max(c.xCoord, Math.max(c.yCoord, c.zCoord));
        light = clamp(light, floor, 1f);
        return new Vec3(c.xCoord + (t[0] * light - c.xCoord) * k,
                c.yCoord + (t[1] * light - c.yCoord) * k,
                c.zCoord + (t[2] * light - c.zCoord) * k);
    }

    // ------------------------------------------------------------------ sky render + mouse

    /** RenderGlobal.renderSky, just before the sun: our patterned dome (sun, moon and stars stay on top). */
    public static void renderDome(float partialTicks) {
        Skybeat s = INSTANCE;
        if (s != null && s.isEnabled()) s.dome.render(partialTicks);
    }

    /** RenderGlobal.renderSky, after vanilla: the player in the sky. */
    public static void renderSky(float partialTicks) {
        Skybeat s = INSTANCE;
        if (s != null && s.isEnabled()) s.stage.render(partialTicks);
    }

    /** The lyrics, after everything in the world (so blocks can cut into them) and before your hand. */
    @com.sunclient.event.SubscribeEvent
    public void onWorldLast(com.sunclient.event.RenderWorldLastEvent e) { words.render(e.partialTicks); com.sunclient.util.WorldResolution.keep(); }

    /**
     * Right mouse button in game. Press on a control: use it. Press elsewhere on the display: start
     * dragging it. True = handled (the click is not passed on to the game).
     */
    public boolean onRightMouse(boolean down) {
        if (!down) return stage.endDrag() | words.endDrag();
        if (!isEnabled() || mc.currentScreen != null || mc.theWorld == null) return false;
        Entity view = mc.getRenderViewEntity();
        if (view == null) return false;
        if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.MISS) return false;
        float[] p = stage.toPanel(view.getLook(1f));
        int id = stage.visible() ? stage.hit(p) : SkybeatStage.NONE;
        if (id == SkybeatStage.NONE || blocked(view)) return words.beginDrag();
        NowPlaying.Track t = NowPlaying.track();
        boolean seek = arrows.is("Seek 10 s");
        switch (id) {
            case SkybeatStage.BODY:
                stage.beginDrag();
                return true;
            case SkybeatStage.PREV:
                if (t == null) return true;
                if (seek) NowPlaying.seek(Math.max(0, NowPlaying.position() - 10));
                else NowPlaying.previous();
                break;
            case SkybeatStage.PLAY:
                NowPlaying.togglePlay();
                break;
            case SkybeatStage.NEXT:
                if (t == null) return true;
                if (seek) NowPlaying.seek(Math.min(t.duration - 1, NowPlaying.position() + 10));
                else NowPlaying.next();
                break;
            case SkybeatStage.BAR:
                if (t != null) NowPlaying.seek(stage.barFraction(p) * t.duration);
                break;
            default:
                return false;
        }
        stage.pulse(id);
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
        s.sung = sung.get(); s.unsung = waitingColour.get(); s.second = gradientColour.get();
        s.glowColour = glowColour.get(); s.shadowColour = shadowColour.get(); s.outlineColour = outlineColour.get(); s.panelColour = panelColour.get();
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
        if (d == 0 || !stage.dragging()) return false;
        size.set(Math.max(25.0, Math.min(300.0, size.get() + (d > 0 ? 5 : -5))));
        return true;
    }

    // ------------------------------------------------------------------ colour helpers

    static float[] hsb(float h, float s, float b) {
        int c = Color.HSBtoRGB(h - (float) Math.floor(h), clamp(s, 0, 1), clamp(b, 0, 1));
        return new float[]{((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f};
    }

    static float[] toHsb(float[] rgb) {
        return Color.RGBtoHSB(Math.round(clamp(rgb[0], 0, 1) * 255), Math.round(clamp(rgb[1], 0, 1) * 255),
                Math.round(clamp(rgb[2], 0, 1) * 255), null);
    }

    /** A bright, readable version of a colour for UI accents (progress bar, labels). */
    static float[] accentOf(float[] rgb) {
        float[] p = toHsb(rgb);
        return p[1] < 0.12f ? new float[]{0.95f, 0.95f, 0.97f} : hsb(p[0], clamp(p[1], 0.35f, 0.72f), 1f);
    }

    static float[] mix(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private static void ease(float[] cur, float[] target, float k) {
        for (int i = 0; i < 3; i++) cur[i] += (target[i] - cur[i]) * k;
    }

    static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }

    static int argb(float[] rgb, float alpha) {
        return (Math.round(clamp(alpha, 0, 1) * 255) << 24) | (Math.round(clamp(rgb[0], 0, 1) * 255) << 16)
                | (Math.round(clamp(rgb[1], 0, 1) * 255) << 8) | Math.round(clamp(rgb[2], 0, 1) * 255);
    }
}

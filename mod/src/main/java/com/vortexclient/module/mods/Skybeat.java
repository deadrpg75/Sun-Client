package com.vortexclient.module.mods;

import com.vortexclient.VortexClient;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.ActionSetting;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ModeSetting;
import com.vortexclient.module.setting.NumberSetting;
import com.vortexclient.util.NowPlaying;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.EntityViewRenderEvent;

import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * Skybeat: whatever Spotify or Apple Music is playing, floating in the sky (cover art, song, artist,
 * controls), with the whole sky painted from the album cover's colours in one of several patterns.
 * Colours fade slowly between songs. Right-click a button in the sky to use it; right-click and hold
 * anywhere else on the display to drag it somewhere else in the sky.
 */
public class Skybeat extends Module {
    public static Skybeat INSTANCE;

    public final ModeSetting theme = add(new ModeSetting("Sky colours",
            "Album cover", "Custom", "Sunset", "Ocean", "Neon", "Sakura", "Midnight", "Vanilla"));
    public final ModeSetting style = add(new ModeSetting("Sky style",
            "Aurora", "Nebula", "Gradient", "Rays", "Waves", "Swirl", "Solid"));
    public final BoolSetting motion = add(new BoolSetting("Sky motion", true));
    public final NumberSetting hue = add(new NumberSetting("Custom hue", 265, 0, 360, 5, "°"));
    public final NumberSetting saturation = add(new NumberSetting("Custom saturation", 65, 0, 100, 5, "%"));
    public final NumberSetting strength = add(new NumberSetting("Sky tint", 85, 0, 100, 5, "%"));
    public final NumberSetting transition = add(new NumberSetting("Transition", 4, 1, 10, 0.5, " s"));
    public final BoolSetting clouds = add(new BoolSetting("Tint clouds", true));
    public final BoolSetting player = add(new BoolSetting("Sky player", true));
    public final ModeSetting position = add(new ModeSetting("Position", "Overhead", "Fixed"));
    public final NumberSetting azimuth = add(new NumberSetting("Direction", 0, 0, 359, 1, "°"));
    public final NumberSetting height = add(new NumberSetting("Elevation", 90, 10, 90, 1, "°"));
    public final NumberSetting size = add(new NumberSetting("Size", 100, 50, 160, 5, "%"));
    public final ModeSetting arrows = add(new ModeSetting("Arrow buttons", "Skip track", "Seek 10 s"));
    public final BoolSetting vinyl = add(new BoolSetting("Vinyl disc", false));
    public final ActionSetting reset = add(new ActionSetting("Display position", "Reset to overhead", new Runnable() {
        public void run() {
            position.set("Overhead");
            height.set(90.0);
        }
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
        super("Skybeat", "Now playing floating in the sky, with the sky painted from the album cover", Category.MODS, true);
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

    void savePosition(float az, float el) {
        position.set("Fixed");
        azimuth.set((double) Math.round(((az % 360) + 360) % 360));
        height.set((double) Math.round(el));
        VortexClient.config.save(VortexClient.modules);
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
        dome.frame(dt);
        stage.frame(dt);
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

    /**
     * Right mouse button in game. Press on a control: use it. Press elsewhere on the display: start
     * dragging it. True = handled (the click is not passed on to the game).
     */
    public boolean onRightMouse(boolean down) {
        if (!down) return stage.endDrag();
        if (!isEnabled() || !player.on() || mc.currentScreen != null || mc.theWorld == null) return false;
        Entity view = mc.getRenderViewEntity();
        if (view == null || !stage.visible()) return false;
        if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.MISS) return false;
        float[] p = stage.toPanel(view.getLook(1f));
        int id = stage.hit(p);
        if (id == SkybeatStage.NONE || blocked(view)) return false;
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

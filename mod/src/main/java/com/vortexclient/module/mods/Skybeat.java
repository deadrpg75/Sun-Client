package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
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
 * Skybeat: whatever Spotify or Apple Music is playing, as a big player hanging in the sky, with the sky,
 * horizon and clouds tinted to the album cover (or a fixed theme). Colours fade slowly between songs.
 * Aim at a button in the sky and right-click it to play / pause, skip or seek.
 */
public class Skybeat extends Module {
    public static Skybeat INSTANCE;

    public final ModeSetting theme = add(new ModeSetting("Sky theme",
            "Album cover", "Custom", "Sunset", "Ocean", "Aurora", "Sakura", "Midnight", "Vanilla"));
    public final NumberSetting hue = add(new NumberSetting("Custom hue", 265, 0, 360, 5, "°"));
    public final NumberSetting saturation = add(new NumberSetting("Custom saturation", 65, 0, 100, 5, "%"));
    public final NumberSetting strength = add(new NumberSetting("Sky tint", 80, 0, 100, 5, "%"));
    public final NumberSetting transition = add(new NumberSetting("Transition", 4, 1, 10, 0.5, " s"));
    public final BoolSetting clouds = add(new BoolSetting("Tint clouds", true));
    public final BoolSetting player = add(new BoolSetting("Sky player", true));
    public final ModeSetting position = add(new ModeSetting("Position", "North", "East", "South", "West"));
    public final NumberSetting height = add(new NumberSetting("Height", 28, 8, 70, 1, "°"));
    public final NumberSetting size = add(new NumberSetting("Size", 100, 50, 160, 5, "%"));
    public final ModeSetting arrows = add(new ModeSetting("Arrow buttons", "Skip track", "Seek 10 s"));
    public final BoolSetting vinyl = add(new BoolSetting("Vinyl disc", true));

    // presets: sky, horizon (0..1 RGB)
    private static final float[][][] PRESETS = {
            {{0.36f, 0.25f, 0.62f}, {1.00f, 0.56f, 0.36f}},   // Sunset
            {{0.10f, 0.45f, 0.82f}, {0.48f, 0.86f, 0.92f}},   // Ocean
            {{0.13f, 0.62f, 0.55f}, {0.58f, 0.46f, 0.96f}},   // Aurora
            {{0.94f, 0.58f, 0.74f}, {1.00f, 0.86f, 0.89f}},   // Sakura
            {{0.07f, 0.08f, 0.24f}, {0.28f, 0.22f, 0.50f}},   // Midnight
    };
    private static final String[] PRESET_NAMES = {"Sunset", "Ocean", "Aurora", "Sakura", "Midnight"};

    final SkybeatStage stage = new SkybeatStage(this);

    // the colours on screen right now; they ease toward the target
    private final float[] sky = new float[3], horizon = new float[3];
    final float[] accent = {1f, 1f, 1f};
    private float amount;                // 0 = vanilla sky, 1 = themed
    private long lastFrame;

    // album palette (from the cover art)
    private float[] albumSky, albumHorizon, albumAccent;
    private int artVersion = -1;

    /** Looking at open sky (no block in the way), refreshed every tick. */
    boolean skyInView;

    public Skybeat() {
        super("Skybeat", "Now playing as a giant player in the sky, with the sky tinted to the album cover", Category.MODS, true);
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
            if (art != null) stage.setArt(art);   // also refreshes the palette through usePalette
        }

        float[][] target = target();
        float k = 1f - (float) Math.exp(-dt / (transition.getFloat() / 3f));
        if (target != null) {
            if (amount < 0.002f) {               // coming from the vanilla sky: start at the new colour
                System.arraycopy(target[0], 0, sky, 0, 3);
                System.arraycopy(target[1], 0, horizon, 0, 3);
            } else {
                ease(sky, target[0], k);
                ease(horizon, target[1], k);
            }
            amount += (1f - amount) * k;
        } else {
            amount += (0f - amount) * k;
        }

        float[] acc = albumAccent != null && NowPlaying.track() != null ? albumAccent
                : target != null ? accentOf(mix(target[0], target[1], 0.3f)) : new float[]{1f, 1f, 1f};
        ease(accent, acc, k);
        stage.frame(dt);
    }

    /** Sky and horizon the theme asks for now, or null for the vanilla sky. */
    private float[][] target() {
        if (theme.is("Vanilla")) return null;
        if (theme.is("Album cover")) {
            if (NowPlaying.track() == null || albumSky == null) return null;
            return new float[][]{albumSky, albumHorizon};
        }
        if (theme.is("Custom")) {
            float h = hue.getFloat() / 360f, s = saturation.getFloat() / 100f;
            return new float[][]{hsb(h, s, 0.86f), hsb(h + 0.04f, s * 0.55f, 0.98f)};
        }
        for (int i = 0; i < PRESET_NAMES.length; i++) if (theme.is(PRESET_NAMES[i])) return PRESETS[i];
        return null;
    }

    /** Called by the stage with the album art's dominant colours (0..1 RGB, second may be null). */
    void usePalette(float[] primary, float[] secondary) {
        float[] p = Color.RGBtoHSB((int) (primary[0] * 255), (int) (primary[1] * 255), (int) (primary[2] * 255), null);
        float s = Math.min(p[1], 0.78f);
        float v = s < 0.15f ? clamp(p[2], 0.42f, 0.72f) : clamp(p[2], 0.5f, 0.9f);
        albumSky = hsb(p[0], s, v);

        float[] base = secondary != null ? secondary : primary;
        float[] b = Color.RGBtoHSB((int) (base[0] * 255), (int) (base[1] * 255), (int) (base[2] * 255), null);
        albumHorizon = mix(hsb(b[0], Math.min(b[1] * 0.7f, 0.6f), clamp(b[2] + 0.2f, 0.75f, 0.98f)), albumSky, 0.35f);
        albumAccent = accentOf(primary);
    }

    // ------------------------------------------------------------------ tinting (called from mixins / events)

    private float tint() { return isEnabled() ? amount * strength.getFloat() / 100f : 0f; }

    /** World.getSkyColor: the sky dome. Keeps vanilla's day / night / rain brightness. */
    public static Vec3 skyColor(Vec3 c) {
        Skybeat s = INSTANCE;
        if (s == null) return c;
        float k = s.tint();
        return k <= 0.001f ? c : blend(c, s.sky, k, 0.08f);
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

    // ------------------------------------------------------------------ sky render + clicks

    /** RenderGlobal.renderSky, after vanilla: draws the player in the sky. */
    public static void renderSky(float partialTicks) {
        Skybeat s = INSTANCE;
        if (s != null && s.isEnabled()) s.stage.render(partialTicks);
    }

    /** Right-click while aiming at a control in the sky. True = handled (the click is not passed on). */
    public boolean onRightClick() {
        if (!isEnabled() || !player.on() || mc.currentScreen != null || mc.theWorld == null) return false;
        Entity view = mc.getRenderViewEntity();
        if (view == null || NowPlaying.track() == null || !stage.visible()) return false;
        if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.MISS) return false;
        int id = stage.hit(stage.toPanel(view.getLook(1f)));
        if (id == SkybeatStage.NONE || blocked(view)) return false;
        NowPlaying.Track t = NowPlaying.track();
        boolean seek = arrows.is("Seek 10 s");
        switch (id) {
            case SkybeatStage.PREV:
                if (seek) NowPlaying.seek(Math.max(0, NowPlaying.position() - 10));
                else NowPlaying.previous();
                break;
            case SkybeatStage.PLAY: NowPlaying.togglePlay(); break;
            case SkybeatStage.NEXT:
                if (seek) NowPlaying.seek(Math.min(t.duration - 1, NowPlaying.position() + 10));
                else NowPlaying.next();
                break;
            case SkybeatStage.BAR: NowPlaying.seek(stage.barFraction(stage.toPanel(view.getLook(1f))) * t.duration); break;
            default: return false;
        }
        stage.pulse(id);
        return true;
    }

    // ------------------------------------------------------------------ colour helpers

    static float[] hsb(float h, float s, float b) {
        int c = Color.HSBtoRGB(h - (float) Math.floor(h), clamp(s, 0, 1), clamp(b, 0, 1));
        return new float[]{((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f};
    }

    /** A bright, readable version of a colour for UI accents (progress bar, labels). */
    static float[] accentOf(float[] rgb) {
        float[] p = Color.RGBtoHSB((int) (rgb[0] * 255), (int) (rgb[1] * 255), (int) (rgb[2] * 255), null);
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

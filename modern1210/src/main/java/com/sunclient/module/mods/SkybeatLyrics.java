package com.sunclient.module.mods;

import com.sunclient.hooks.SkyGpu;
import com.sunclient.lyrics.Lyrics;
import com.sunclient.lyrics.LyricsPainter;
import com.sunclient.lyrics.LyricsPlace;
import com.sunclient.lyrics.LyricsStyle;
import com.sunclient.util.NowPlaying;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;

/**
 * The words being sung, standing in the world ahead of you. Drawn twice against the world's depth: where the text is in
 * the open as it is, and where a block is in front of it with its colours turned round, so it stays readable.
 */
public final class SkybeatLyrics {
    private final Skybeat mod;
    private final Minecraft mc = Minecraft.getInstance();
    private final LyricsPlace place = new LyricsPlace();
    private final LyricsPainter painter = new LyricsPainter(new LyricsPainter.Files() {
        public InputStream font(String name) {
            String f = name.equals("Inter") ? "inter-medium" : name.equals("Sora") ? "sora-semibold" : "inter-bold";
            return SkybeatLyrics.class.getResourceAsStream("/assets/sunclient/font/" + f + ".ttf");
        }
        public BufferedImage letters() throws Exception {
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(ResourceLocation.fromNamespaceAndPath("minecraft", "textures/font/ascii.png"))) {
                return javax.imageio.ImageIO.read(in);
            }
        }
    }, true);
    private SkyGpu normal, inverse, oldNormal, oldInverse;           // old = the line before, while it fades out
    private long line = Long.MIN_VALUE;
    private LyricsStyle style;
    private long styleAt;

    SkybeatLyrics(Skybeat mod) { this.mod = mod; }

    static File folder() { return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("sunclient").resolve("lyrics").toFile(); }

    /** After the world, before the hand: {@code target} holds the world's picture and depth. */
    public void render(com.mojang.blaze3d.pipeline.RenderTarget target) {

        if (!mod.on() || !mod.lyrics.on() || mc.level == null) return;
        NowPlaying.Track t = NowPlaying.track();
        if (t == null) return;
        Lyrics.Song song = Lyrics.of(t.title, t.artist, t.album, t.duration, folder());
        if (song == null) return;
        long now = System.currentTimeMillis();
        if (style == null || now - styleAt > 100) { style = mod.lyricsStyle(); styleAt = now; }
        painter.show(song, NowPlaying.position() + mod.timing.getFloat(), t.playing(), style);
        if (!painter.anything) return;

        boolean turned = style.behind.equals("Inverted");
        if (normal == null) {
            float[] quad = {-1, 1, 0, 0, 0, -1, -1, 0, 0, 1, 1, -1, 0, 1, 1, 1, 1, 0, 1, 0};
            normal = new SkyGpu("Sun lyrics", LyricsPainter.W, LyricsPainter.H, false, quad, 1);
            inverse = new SkyGpu("Sun lyrics inverted", LyricsPainter.W, LyricsPainter.H, false, quad, 1);
            oldNormal = new SkyGpu("Sun lyrics before", LyricsPainter.W, LyricsPainter.H, false, quad, 1);
            oldInverse = new SkyGpu("Sun lyrics before inverted", LyricsPainter.W, LyricsPainter.H, false, quad, 1);
        }
        net.minecraft.client.Camera camera = mc.gameRenderer.getMainCamera();
        net.minecraft.world.phys.Vec3 eye = camera.position();
        yaw = camera.getYRot(); pitch = camera.getXRot();
        net.minecraft.world.entity.Entity me = mc.getCameraEntity();
        boolean stands = me == null || me.onGround() || me.isInWater() || me.isPassenger()
                || me instanceof net.minecraft.world.entity.player.Player pl && (pl.getAbilities().flying || pl.isFallFlying());
        place.me(yaw, pitch, eye.x, eye.y, eye.z, stands);
        if (painter.fresh) synchronized (painter.pixels) {
            if (painter.line != line) {
                line = painter.line;
                if (style.apart) {          // the new line goes where you look; the picture of the old one stays and fades
                    SkyGpu n = normal, i = inverse;
                    normal = oldNormal; inverse = oldInverse; oldNormal = n; oldInverse = i;
                    place.jump(camera.getYRot(), camera.getXRot(), mod.textHeight.getFloat(), mod.side.get(), mod.sideAngle.getFloat(), eye.x, eye.z);
                    if (System.getProperty("sun.testtrack") != null)
                        com.sunclient.SunClient.LOG.info("[lyrics] line {} at {}s: looking {} / {}, placed {} / {}", (int) line, (float) NowPlaying.position(), camera.getYRot(), camera.getXRot(), place.azimuth - 180, place.elevation);
                }
            }
            normal.uploadRgba(painter.pixels);
            if (turned) inverse.uploadRgba(painter.inverse);
            painter.fresh = false;
        }

        place();
        double lift = place.lift(eye.y);
        boolean stays = style.apart && !mod.walks.on();
        float leaving = style.apart ? place.leaving() : 0;
        if (leaving > 0) draw(target, camera, oldNormal, turned ? oldInverse : oldNormal, place.oldAzimuth, place.oldElevation, leaving,
                stays ? place.oldX - eye.x : 0, stays ? place.oldY - eye.y : lift, stays ? place.oldZ - eye.z : 0);
        draw(target, camera, normal, turned ? inverse : normal, place.azimuth, place.elevation, 1, stays ? place.x - eye.x : 0, stays ? place.y - eye.y : lift, stays ? place.z - eye.z : 0);
    }

    private float held;

    /** How strongly the panel behind the text shows that you can take it. */
    float held() { return held; }

    boolean dragging() { return place.dragging(); }

    /** Lyrics with a place of their own (Fixed, or beside the player): stand still, look at them, hold right-click. So a sword or food is never blocked in a fight. */
    private boolean takeable() {
        String p = mod.lyricsPlace();
        return mc.screen == null && (p.equals("Fixed") || p.equals("Player")) && place.still(0.7f) && aimed();
    }

    private boolean aimed() { return shownAt != 0 && System.nanoTime() - shownAt < 300_000_000L && place.aimed(yaw, pitch, mod.textSize.getFloat() / 100f * 0.85f, painter.box, (float) LyricsPainter.H / LyricsPainter.W); }

    boolean beginDrag() {
        if (!takeable()) return false;
        place.grab(yaw, pitch);
        return true;
    }

    boolean endDrag() {
        if (!place.dragging()) return false;
        place.drop();
        mod.saveLyrics(place.azimuth, place.elevation);
        return true;
    }

    private float yaw, pitch;
    private long shownAt;

    /** Where the lyrics are this frame. */
    private void place() {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - shownAt) / 1e9f);
        shownAt = now;
        float half = mod.textSize.getFloat() / 100f * 0.85f;
        place.size(half * LyricsPainter.H / LyricsPainter.W * Math.max(0.2f, painter.box[3]));
        if (place.dragging()) {
            if (mc.screen != null || !mc.options.keyUse.isDown()) endDrag(); else place.drag(yaw, pitch);
        }
        held += ((place.dragging() ? 0.55f : takeable() ? 0.35f : 0) - held) * (1 - (float) Math.exp(-dt / 0.1f));
        if (held < 0.01f) held = 0;
        if (mod.lyricsPlace().equals("Player")) place.lock(mod.playerAzimuth(), mod.playerElevation(), mod.across.getFloat(), mod.up.getFloat(), mod.sunSky() ? mod.sunSize() * 1.35f : 0);
        else place.frame(mod.place.get(), yaw, pitch, mod.textAzimuth.getFloat(), mod.textHeight.getFloat());
    }

    private void draw(com.mojang.blaze3d.pipeline.RenderTarget target, net.minecraft.client.Camera camera, SkyGpu open, SkyGpu behind,
                      float azimuth, float elevation, float alpha, double dx, double dy, double dz) {
        float d = mod.distance.getFloat(), w = d * mod.textSize.getFloat() / 100f * 0.85f;
        Matrix4f m = new Matrix4f().rotation(camera.rotation().conjugate(new Quaternionf())).translate((float) dx, (float) dy, (float) dz)
                .rotateY((float) Math.toRadians(-place.baseAzimuth)).rotateX((float) Math.toRadians(place.baseElevation))
                .rotateY((float) Math.toRadians(-azimuth)).rotateX((float) Math.toRadians(elevation))
                .translate(0, 0, -d).scale(w, w * LyricsPainter.H / LyricsPainter.W, 1);
        open.drawInWorld(target, m, 0, alpha);
        if (!style.behind.equals("Hidden"))
            behind.drawInWorld(target, m, style.behind.equals("Negative") ? 2 : 1, style.behind.equals("Dimmed") ? 0.3f * alpha : alpha);
    }
}

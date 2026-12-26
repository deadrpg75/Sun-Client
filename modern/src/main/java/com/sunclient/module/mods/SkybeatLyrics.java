package com.sunclient.module.mods;

import com.sunclient.hooks.SkyGpu;
import com.sunclient.lyrics.Lyrics;
import com.sunclient.lyrics.LyricsPainter;
import com.sunclient.lyrics.LyricsPlace;
import com.sunclient.lyrics.LyricsStyle;
import com.sunclient.util.NowPlaying;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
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
    private final LyricsPlace place = new LyricsPlace();
    private final LyricsPainter painter = new LyricsPainter(new LyricsPainter.Files() {
        public InputStream font(String name) {
            String f = name.equals("Inter") ? "inter-medium" : name.equals("Sora") ? "sora-semibold" : "inter-bold";
            return SkybeatLyrics.class.getResourceAsStream("/assets/sunclient/font/" + f + ".ttf");
        }
        public BufferedImage letters() throws Exception {
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(Identifier.fromNamespaceAndPath("minecraft", "textures/font/ascii.png"))) {
                return javax.imageio.ImageIO.read(in);
            }
        }
    }, true);
    private SkyGpu normal, inverse;
    private LyricsStyle style;
    private long styleAt;

    SkybeatLyrics(Skybeat mod) { this.mod = mod; }

    static File folder() { return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("sunclient").resolve("lyrics").toFile(); }

    /** After the world, before the hand: {@code target} holds the world's picture and depth. */
    public void render(com.mojang.blaze3d.pipeline.RenderTarget target) {
        Minecraft mc = Minecraft.getInstance();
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
        }
        if (painter.fresh) synchronized (painter.pixels) {
            normal.uploadRgba(painter.pixels);
            if (turned) inverse.uploadRgba(painter.inverse);
            painter.fresh = false;
        }

        net.minecraft.client.Camera camera = mc.gameRenderer.getMainCamera();
        place.frame(mod.place.get(), camera.yRot(), camera.xRot(), mod.textAzimuth.getFloat(), mod.textHeight.getFloat());
        float d = mod.distance.getFloat(), w = d * mod.textSize.getFloat() / 100f * 0.85f;
        Matrix4f m = new Matrix4f().rotation(camera.rotation().conjugate(new Quaternionf()))
                .rotateY((float) Math.toRadians(-place.azimuth)).rotateX((float) Math.toRadians(place.elevation))
                .translate(0, 0, -d).scale(w, w * LyricsPainter.H / LyricsPainter.W, 1);
        normal.drawInWorld(target, m, 0, 1f);
        if (!style.behind.equals("Hidden"))
            (turned ? inverse : normal).drawInWorld(target, m, style.behind.equals("Negative") ? 2 : 1, style.behind.equals("Dimmed") ? 0.3f : 1f);
    }
}

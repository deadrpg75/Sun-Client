package com.sunclient.module.hud;

import com.mojang.blaze3d.platform.NativeImage;
import com.sunclient.module.HudModule;
import com.sunclient.module.Setting;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Text;
import com.sunclient.util.NowPlaying;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.awt.image.BufferedImage;

/** Spotify / Apple Music: album art, title, artist, album, time left and a progress bar (1.8.9's Music HUD). */
public final class MusicHud extends HudModule {
    final Setting.Bool background = add(new Setting.Bool("Background", true));
    final Setting.Bool showArt = add(new Setting.Bool("Album art", true));
    final Setting.Bool showAlbum = add(new Setting.Bool("Album name", true));
    final Setting.Bool showIdle = add(new Setting.Bool("Show when nothing plays", false));
    final Setting.Color accent = add(new Setting.Color("Bar color", 0xFFFFFFFF));
    private static final int H = 52;
    private static final ResourceLocation ART = ResourceLocation.fromNamespaceAndPath("sunclient", "music_art");
    private int artVersion = -1;
    private boolean hasArt;

    public MusicHud() {
        super("music", "Music", "Now playing with controls", false, 0.005, 0.80, 0, 0);
    }

    @Override protected void onEnable() { NowPlaying.start(); }
    @Override protected void onDisable() { NowPlaying.stop(); }

    @Override public boolean empty() { return NowPlaying.track() == null && !showIdle.on(); }
    @Override public int width() { return 170; }
    @Override public int height() { return H; }

    @Override public void render(GuiGraphics g, boolean preview) {
        RenderUtil.G = g;
        NowPlaying.Track t = NowPlaying.track();
        int w = width();
        if (background.on()) RenderUtil.roundedRect(0, 0, w, H, 6, 0x9A000000);
        float tx = 6;
        if (showArt.on()) { drawArt(g, 6, 6, H - 12); tx = H; }
        float right = w - 7;
        if (t == null) {
            String msg = NowPlaying.error() != null ? "Can't reach your music app" : preview ? "Song title" : "Nothing playing";
            Text.draw(msg, tx, 8, 8.5f, Text.SEMIBOLD, 0xFFFFFFFF);
            Text.draw(!System.getProperty("os.name", "").startsWith("Mac") && !System.getProperty("os.name", "").startsWith("Windows") && !preview ? "Now playing needs macOS or Windows"
                    : NowPlaying.error() != null ? "Allow it under Privacy → Automation" : "Play something in any music app",
                    tx, 20, 6.5f, Text.MEDIUM, 0xB3FFFFFF);
            return;
        }
        float maxW = right - tx;
        Text.draw(Text.trim(t.title, maxW, 8.5f, Text.BOLD), tx, 5, 8.5f, Text.BOLD, 0xFFFFFFFF);
        Text.draw(Text.trim(t.artist, maxW, 7, Text.MEDIUM), tx, 16.5f, 7, Text.MEDIUM, 0xD9FFFFFF);
        if (showAlbum.on()) Text.draw(Text.trim(t.album, maxW, 6.5f, Text.REGULAR), tx, 26, 6.5f, Text.REGULAR, 0x99FFFFFF);
        float cy = 41;
        double pos = NowPlaying.position();
        String times = clock(pos) + "  ·  -" + clock(Math.max(0, t.duration - pos));
        Text.right(times, right, cy - Text.height(6.5f) / 2f, 6.5f, Text.MEDIUM, 0xB3FFFFFF);
        if (t.playing()) { RenderUtil.rect(tx + 1, cy - 4, 2.4f, 8, 0xD0FFFFFF); RenderUtil.rect(tx + 5.6f, cy - 4, 2.4f, 8, 0xD0FFFFFF); }
        else RenderUtil.triangle(tx + 1, cy - 4.5f, tx + 1, cy + 4.5f, tx + 8.5f, cy, 0xD0FFFFFF);
        float py = H - 8, pw = right - tx;
        float frac = t.duration > 0 ? (float) (pos / t.duration) : 0;
        RenderUtil.roundedRect(tx, py, pw, 1.8f, 1, 0x40FFFFFF);
        RenderUtil.roundedRect(tx, py, pw * frac, 1.8f, 1, accent.argb() | 0xFF000000);
    }

    private void drawArt(GuiGraphics g, float x, float y, float s) {
        if (NowPlaying.artVersion() != artVersion) {
            artVersion = NowPlaying.artVersion();
            BufferedImage b = NowPlaying.art();
            hasArt = false;
            if (b != null) {
                NativeImage img = new NativeImage(b.getWidth(), b.getHeight(), false);
                for (int py = 0; py < b.getHeight(); py++) for (int px = 0; px < b.getWidth(); px++) img.setPixel(px, py, b.getRGB(px, py) | 0xFF000000);
                Minecraft.getInstance().getTextureManager().register(ART, new DynamicTexture(() -> "Sun Client album art", img));
                hasArt = true;
            }
        }
        if (!hasArt) { RenderUtil.roundedRect(x, y, s, s, 4, 0x33FFFFFF); return; }
        int is = Math.round(s);
        g.blit(RenderPipelines.GUI_TEXTURED, ART, Math.round(x), Math.round(y), 0, 0, is, is, is, is);
    }

    private static String clock(double sec) {
        int s = (int) Math.max(0, sec);
        return s / 60 + ":" + String.format("%02d", s % 60);
    }
}

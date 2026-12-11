package com.sunclient.module.hud;

import com.sunclient.SunClient;
import com.sunclient.module.setting.KeySetting;
import com.sunclient.gui.RenderUtil;
import com.sunclient.gui.Text;
import com.sunclient.module.Category;
import com.sunclient.module.HudModule;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.util.NowPlaying;
import com.sunclient.util.Retina;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/**
 * Now playing from Spotify or Apple Music: album art, title, artist, album, a progress bar with time left
 * and previous / play-pause / next. With chat or the pause menu open, the buttons can be clicked and the
 * bar dragged to seek.
 */
public class MusicHud extends HudModule {
    private static final int W = 184, H = 60;

    public final KeySetting key = add(new KeySetting("Play / pause key", SunClient.MUSIC_PLAY));
    public final KeySetting key1 = add(new KeySetting("Next song key", SunClient.MUSIC_NEXT));
    public final KeySetting key2 = add(new KeySetting("Previous song key", SunClient.MUSIC_PREV));
    public final BoolSetting background = add(new BoolSetting("Background", true));
    public final BoolSetting showArt = add(new BoolSetting("Album art", true));
    public final BoolSetting showAlbum = add(new BoolSetting("Album name", true));
    public final BoolSetting showIdle = add(new BoolSetting("Show when nothing plays", false));
    public final ColorSetting accent = add(new ColorSetting("Bar color", 0xFFFFFFFF));

    private ResourceLocation artTex;
    private DynamicTexture artDyn;
    private int artVersion = -1;
    private boolean seeking;
    private float seekFraction;
    private boolean wasDown;

    public MusicHud() {
        super("Music", "Spotify, Apple Music or any player: song, artist, album art, time left and controls", Category.HUD, false, 0.005f, 0.80f);
    }

    @Override
    protected void onEnable() { NowPlaying.start(); }

    @Override
    protected void onDisable() { NowPlaying.stop(); }

    @Override
    public int getWidth(boolean editing) {
        return editing || showIdle.on() || NowPlaying.track() != null ? W - (showArt.on() ? 0 : 52) : 0;
    }

    @Override
    public int getHeight(boolean editing) { return H; }

    private boolean interactive() { return mc.currentScreen instanceof GuiChat || mc.currentScreen instanceof GuiIngameMenu; }

    /** Mouse position in this widget's own units, or null. */
    private float[] localMouse() {
        if (!interactive()) return null;
        ScaledResolution sr = new ScaledResolution(mc);
        float gx = Retina.px(Mouse.getX()) * sr.getScaledWidth() / (float) mc.displayWidth;
        float gy = sr.getScaledHeight() - Retina.px(Mouse.getY()) * sr.getScaledHeight() / (float) mc.displayHeight - 1;
        return new float[]{(gx - screenX(sr, false)) / getScale(), (gy - screenY(sr, false)) / getScale()};
    }

    private static boolean in(float[] m, float x, float y, float w, float h) {
        return m != null && m[0] >= x && m[0] < x + w && m[1] >= y && m[1] < y + h;
    }

    @Override
    public void render(boolean editing) {
        NowPlaying.Track t = NowPlaying.track();
        int w = getWidth(editing);
        if (background.on()) RenderUtil.roundedRect(0, 0, w, H, 6, 0x9A000000);

        float tx = 6;
        if (showArt.on()) {
            drawArt(6, 6, H - 12);
            tx = H;
        }
        float right = w - 7;
        if (t == null && !com.sunclient.util.OS.isMac() && !com.sunclient.util.OS.isWindows()) {
            Text.draw("Music needs macOS for now", tx, 8, 8.5f, Text.SEMIBOLD, 0xFFFFFFFF);
            Text.draw("Spotify / Apple Music on a Mac", tx, 20, 6.5f, Text.MEDIUM, 0xB3FFFFFF);
            return;
        }
        if (t == null) {
            String msg = NowPlaying.error() != null ? "Can't reach your music app" : "Nothing playing";
            Text.draw(msg, tx, 8, 8.5f, Text.SEMIBOLD, 0xFFFFFFFF);
            Text.draw(NowPlaying.error() != null ? "Allow it under Privacy → Automation" : (com.sunclient.util.OS.isWindows() ? "Play something in Spotify or any player" : "Play something in Spotify or Music"),
                    tx, 20, 6.5f, Text.MEDIUM, 0xB3FFFFFF);
            return;
        }
        float maxW = right - tx;
        Text.draw(Text.trim(t.title, maxW, 8.5f, Text.BOLD), tx, 5, 8.5f, Text.BOLD, 0xFFFFFFFF);
        Text.draw(Text.trim(t.artist, maxW, 7, Text.MEDIUM), tx, 16.5f, 7, Text.MEDIUM, 0xD9FFFFFF);
        if (showAlbum.on()) Text.draw(Text.trim(t.album, maxW, 6.5f, Text.REGULAR), tx, 26, 6.5f, Text.REGULAR, 0x99FFFFFF);

        float[] m = localMouse();
        // controls
        float cy = 41, bx = tx;
        boolean prevO = in(m, bx - 2, cy - 6, 14, 12), playO = in(m, bx + 13, cy - 7, 16, 14), nextO = in(m, bx + 30, cy - 6, 14, 12);
        int on = 0xFFFFFFFF, off = 0xD0FFFFFF;
        if (playO) RenderUtil.circle(bx + 21, cy, 7.5f, 0x33FFFFFF);
        // previous: bar + triangle
        RenderUtil.rect(bx, cy - 3.5f, 1.4f, 7, prevO ? on : off);
        RenderUtil.triangle(bx + 8.5f, cy - 3.5f, bx + 8.5f, cy + 3.5f, bx + 1.6f, cy, prevO ? on : off);
        // play / pause
        if (t.playing()) {
            RenderUtil.rect(bx + 17.5f, cy - 4, 2.4f, 8, playO ? on : off);
            RenderUtil.rect(bx + 22.1f, cy - 4, 2.4f, 8, playO ? on : off);
        } else {
            RenderUtil.triangle(bx + 18, cy - 4.5f, bx + 18, cy + 4.5f, bx + 25.5f, cy, playO ? on : off);
        }
        // next: triangle + bar
        RenderUtil.triangle(bx + 32, cy - 3.5f, bx + 32, cy + 3.5f, bx + 38.9f, cy, nextO ? on : off);
        RenderUtil.rect(bx + 39.1f, cy - 3.5f, 1.4f, 7, nextO ? on : off);

        double pos = seeking ? seekFraction * t.duration : NowPlaying.position();
        String times = clock(pos) + "  ·  -" + clock(Math.max(0, t.duration - pos));
        Text.right(times, right, cy - Text.height(6.5f) / 2f, 6.5f, Text.MEDIUM, 0xB3FFFFFF);

        // progress bar
        float py = H - 8, pw = right - tx;
        boolean barO = in(m, tx - 2, py - 4, pw + 4, 9) || seeking;
        float frac = t.duration > 0 ? (float) (pos / t.duration) : 0;
        RenderUtil.roundedRect(tx, py, pw, barO ? 2.4f : 1.8f, 1, 0x40FFFFFF);
        RenderUtil.roundedRect(tx, py, pw * frac, barO ? 2.4f : 1.8f, 1, accent.argb() | 0xFF000000);
        if (barO) RenderUtil.circle(tx + pw * frac, py + 1.2f, 3.2f, 0xFFFFFFFF);

        // clicks and dragging (only while chat / pause menu is open)
        boolean down = m != null && Mouse.isButtonDown(0);
        if (down && !wasDown) {
            if (prevO) NowPlaying.previous();
            else if (playO) NowPlaying.togglePlay();
            else if (nextO) NowPlaying.next();
            else if (in(m, tx - 2, py - 4, pw + 4, 9)) seeking = true;
        }
        if (seeking && m != null) seekFraction = Math.max(0, Math.min(1, (m[0] - tx) / pw));
        if (seeking && !down) {
            NowPlaying.seek(seekFraction * t.duration);
            seeking = false;
        }
        wasDown = down;
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    private void drawArt(float x, float y, float s) {
        if (NowPlaying.artVersion() != artVersion) {
            artVersion = NowPlaying.artVersion();
            if (artDyn != null) artDyn.deleteGlTexture();
            artDyn = null;
            artTex = null;
            if (NowPlaying.art() != null) {
                artDyn = new DynamicTexture(NowPlaying.art());
                artTex = mc.getTextureManager().getDynamicTextureLocation("sun_album", artDyn);
            }
        }
        if (artTex == null) {
            RenderUtil.roundedRect(x, y, s, s, 4, 0x33FFFFFF);
            RenderUtil.circle(x + s / 2f, y + s / 2f, s * 0.22f, 0x55FFFFFF);
            RenderUtil.circle(x + s / 2f, y + s / 2f, s * 0.07f, 0x99000000);
            return;
        }
        mc.getTextureManager().bindTexture(artTex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        Gui.drawModalRectWithCustomSizedTexture((int) x, (int) y, 0, 0, (int) s, (int) s, s, s);
    }

    private static String clock(double seconds) {
        int s = (int) Math.round(seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }
}

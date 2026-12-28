package com.sunclient.module.mods;

import com.sunclient.lyrics.Lyrics;
import com.sunclient.lyrics.LyricsPainter;
import com.sunclient.lyrics.LyricsPlace;
import com.sunclient.lyrics.LyricsStyle;
import com.sunclient.util.NowPlaying;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.IntBuffer;

/**
 * The words being sung, standing in the world ahead of you. Drawn twice against the world's depth: where the text is in
 * the open as it is, and where a block is in front of it with its colours turned round, so it stays readable.
 */
final class SkybeatLyrics {
    private final Skybeat mod;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final LyricsPlace place = new LyricsPlace();
    private final LyricsPainter painter = new LyricsPainter(new LyricsPainter.Files() {
        public InputStream font(String name) {
            String f = name.equals("Inter") ? "Inter-Medium" : name.equals("Sora") ? "Sora-SemiBold" : "Inter-Bold";
            return SkybeatLyrics.class.getResourceAsStream("/assets/sun/fonts/" + f + ".ttf");
        }
        public BufferedImage letters() throws Exception {
            InputStream in = mc.getResourceManager().getResource(new ResourceLocation("textures/font/ascii.png")).getInputStream();
            try { return javax.imageio.ImageIO.read(in); } finally { in.close(); }
        }
    }, false);
    private int normal = -1, inverse = -1, oldNormal, oldInverse;           // old = the line before, while it fades out
    private long line = Long.MIN_VALUE;
    private IntBuffer buffer;
    private LyricsStyle style;
    private long styleAt;

    SkybeatLyrics(Skybeat mod) { this.mod = mod; }

    static File folder() { return new File(com.sunclient.config.ClientSettings.dir(), "lyrics"); }

    void render(float partial) {
        Entity view = mc.getRenderViewEntity();
        if (!mod.isEnabled() || !mod.lyrics.on() || view == null) return;
        NowPlaying.Track t = NowPlaying.track();
        if (t == null) return;
        Lyrics.Song song = Lyrics.of(t.title, t.artist, t.album, t.duration, folder());
        if (song == null) return;
        long now = System.currentTimeMillis();
        if (style == null || now - styleAt > 100) { style = mod.lyricsStyle(); styleAt = now; }
        painter.show(song, NowPlaying.position() + mod.timing.getFloat(), t.playing(), style);
        if (!painter.anything) return;

        boolean turned = style.behind.equals("Inverted");
        painter.wide(mod.textSize.getFloat() / 100f * 0.85f * mc.displayHeight / (float) Math.tan(Math.toRadians(mc.gameSettings.fovSetting / 2)));
        yaw = view.prevRotationYaw + (view.rotationYaw - view.prevRotationYaw) * partial;
        pitch = view.prevRotationPitch + (view.rotationPitch - view.prevRotationPitch) * partial;
        double x = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial, y = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial,
                z = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
        boolean stands = view.onGround || view.isInWater() || view.ridingEntity != null
                || view instanceof net.minecraft.entity.player.EntityPlayer && ((net.minecraft.entity.player.EntityPlayer) view).capabilities.isFlying;
        place.me(yaw, pitch, x, y, z, stands);
        if (painter.fresh || normal < 0) synchronized (painter.lock) {
            boolean all = detail != painter.detail;
            if (all) make(painter.detail);
            if (painter.line != line) {
                line = painter.line;
                if (style.apart) {          // the new line goes where you look; the picture of the old one stays and fades
                    int n = normal, i = inverse;
                    normal = oldNormal; inverse = oldInverse; oldNormal = n; oldInverse = i;
                    all = true;             // this texture still holds an older line
                    place.jump(yaw, pitch, mod.textHeight.getFloat(), mod.side.get(), mod.sideAngle.getFloat(), x, z);
                }
            }
            if (turned != wasTurned) { wasTurned = turned; all = true; }
            int y0 = all ? 0 : painter.top, y1 = all ? LyricsPainter.H * detail : painter.bottom;
            upload(normal, painter.pixels, y0, y1);
            if (turned) upload(inverse, painter.inverse, y0, y1);
            painter.top = painter.bottom = 0;
            painter.fresh = false;
        }

        place();
        double lift = place.lift(y);
        boolean stays = style.apart && !mod.walks.on();
        float leaving = style.apart ? place.leaving() : 0;
        if (leaving > 0) draw(view, oldNormal, turned ? oldInverse : oldNormal, place.oldAzimuth, place.oldElevation, leaving,
                stays ? place.oldX - x : 0, stays ? place.oldY - y : lift, stays ? place.oldZ - z : 0);
        draw(view, normal, turned ? inverse : normal, place.azimuth, place.elevation, 1, stays ? place.x - x : 0, stays ? place.y - y : lift, stays ? place.z - z : 0);
    }

    private boolean wasTurned;
    private int detail;

    private void make(int d) {
        detail = d;
        if (normal < 0) { normal = texture(); inverse = texture(); oldNormal = texture(); oldInverse = texture(); }
        buffer = BufferUtils.createIntBuffer(LyricsPainter.W * d * LyricsPainter.H * d);         // empty, like the pictures at first
        for (int id : new int[]{normal, inverse, oldNormal, oldInverse}) {
            GlStateManager.bindTexture(id);
            buffer.clear();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, LyricsPainter.W * d, LyricsPainter.H * d, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buffer);
        }
    }

    private float held;

    /** How strongly the panel behind the text shows that you can take it. */
    float held() { return held; }

    boolean dragging() { return place.dragging(); }

    /** Lyrics with a place of their own (Fixed, or beside the player): stand still, look at them, hold right-click. So a sword or food is never blocked in a fight. */
    private boolean takeable() {
        String p = mod.lyricsPlace();
        return mc.currentScreen == null && (p.equals("Fixed") || p.equals("Player")) && place.still(0.7f) && aimed();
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
            if (mc.currentScreen != null || !org.lwjgl.input.Mouse.isButtonDown(1)) endDrag(); else place.drag(yaw, pitch);
        }
        held += ((place.dragging() ? 0.55f : takeable() ? 0.35f : 0) - held) * (1 - (float) Math.exp(-dt / 0.1f));
        if (held < 0.01f) held = 0;
        if (mod.lyricsPlace().equals("Player")) place.lock(mod.stage.azimuth(), mod.stage.elevation(), mod.across.getFloat(), mod.up.getFloat(), mod.sunSky() ? mod.stage.sunRadius() * 1.35f : 0);
        else place.frame(mod.place.get(), yaw, pitch, mod.textAzimuth.getFloat(), mod.textHeight.getFloat());
    }

    private void draw(final Entity view, final int open, final int behind, final float azimuth, final float elevation, final float alpha, final double dx, final double dy, final double dz) {
        // a smaller world (Retina "Menus only") is stretched first, so the text gets the window's full resolution
        if (com.sunclient.util.WorldResolution.later(new Runnable() { public void run() { draw(view, open, behind, azimuth, elevation, alpha, dx, dy, dz); } })) return;
        float d = mod.distance.getFloat(), w = d * mod.textSize.getFloat() / 100f * 0.85f, h = w * LyricsPainter.H / LyricsPainter.W;

        GlStateManager.pushMatrix();
        GlStateManager.translate(dx, dy + view.getEyeHeight(), dz);
        GlStateManager.rotate(-place.baseAzimuth, 0, 1, 0);
        GlStateManager.rotate(place.baseElevation, 1, 0, 0);
        GlStateManager.rotate(-azimuth, 0, 1, 0);
        GlStateManager.rotate(elevation, 1, 0, 0);
        GlStateManager.translate(0, 0, -d);
        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        mc.entityRenderer.disableLightmap();
        GlStateManager.disableCull();
        GlStateManager.disableAlpha();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        try {
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            quad(open, w, h, alpha, com.sunclient.util.WorldResolution.OPEN);
            if (!style.behind.equals("Hidden")) {
                GlStateManager.depthFunc(GL11.GL_GREATER);
                if (style.behind.equals("Negative"))       // what is behind the letters, with its colours turned round
                    GlStateManager.tryBlendFuncSeparate(GL11.GL_ONE_MINUS_DST_COLOR, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
                quad(behind, w, h, style.behind.equals("Dimmed") ? 0.3f * alpha : alpha, com.sunclient.util.WorldResolution.COVERED);
            }
        } finally {
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.disableBlend();
            GlStateManager.depthMask(true);
            GlStateManager.enableAlpha();
            GlStateManager.enableCull();
            GlStateManager.color(1f, 1f, 1f, 1f);
            GlStateManager.popMatrix();
        }
    }

    private static void quad(int texture, float w, float h, float a, int kind) {
        GlStateManager.bindTexture(texture);
        GlStateManager.resetColor();
        GlStateManager.color(a, a, a, a);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer b = tess.getWorldRenderer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        b.pos(-w, h, 0).tex(0, 0).endVertex();
        b.pos(-w, -h, 0).tex(0, 1).endVertex();
        b.pos(w, -h, 0).tex(1, 1).endVertex();
        b.pos(w, h, 0).tex(1, 0).endVertex();
        com.sunclient.util.WorldResolution.shade(kind);
        tess.draw();
        com.sunclient.util.WorldResolution.shaded();
    }

    private static int texture() {
        int id = GL11.glGenTextures();
        GlStateManager.bindTexture(id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        return id;
    }

    private void upload(int id, int[] argb, int y0, int y1) {
        if (y1 <= y0) return;
        int w = LyricsPainter.W * detail;
        buffer.clear();
        buffer.put(argb, y0 * w, (y1 - y0) * w).flip();
        GlStateManager.bindTexture(id);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, y0, w, y1 - y0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buffer);
    }
}

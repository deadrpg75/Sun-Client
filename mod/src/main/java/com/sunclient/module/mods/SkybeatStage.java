package com.sunclient.module.mods;

import com.sunclient.gui.RenderUtil;
import com.sunclient.gui.Text;
import com.sunclient.gui.font.TTF;
import com.sunclient.util.NowPlaying;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * The Skybeat display: cover art with the song, artist, progress bar and buttons beside it, floating in
 * the sky with no background. Drawn right after the vanilla sky (terrain and clouds pass in front of it),
 * {@link #D} blocks from the camera like the sun, so it sits at "infinity". Overhead it turns with the
 * player so it always reads the right way up; it can also be dragged to a fixed spot.
 */
final class SkybeatStage {
    static final int NONE = 0, PREV = 1, PLAY = 2, NEXT = 3, BAR = 4, BODY = 5;

    private static final float W = 330, H = 120, D = 100;
    private static final float AX = 14, AY = 14, ART = 92, ART_R = 9;
    private static final float COL_R = W - 16, DISC_R = ART / 2f - 3f, LABEL_R = 17;
    /** How far the playing disc slides out: its whole label clears the cover, so you can see it spin. */
    private static final float DISC_OUT = ART / 2f + LABEL_R + 1;
    private static final float BAR_Y = 74, CY = 101, GAP = 32;
    /** Where the text beside the cover starts (further right with the disc on), its width and its middle. */
    private float colX = 152, colW = COL_R - colX, midX = colX + colW / 2f;
    /** The middle of the cover and of the sun (Rays sky), the sun's size and how much of it the cover fills. */
    private static final float MX = AX + ART / 2f, MY = AY + ART / 2f, SUN_R = 46, IN_R = 37.5f;
    /** 0 = only the cover (or the sun), 1 = the song, progress bar and buttons beside it are out. */
    private float open;
    private long lookedAt;
    private static final float UNIT = 0.24f;            // blocks per layout unit at 100% size
    private static final int TEX = 256;

    private final Skybeat mod;
    private final Minecraft mc = Minecraft.getMinecraft();

    private float dt, time, alpha, hint, discOut = 0.25f, discAngle, discSpeed, barPointer;
    private final float[] hover = new float[6], pulse = new float[6], eq = new float[4];
    private float curAz, curEl = 90f;          // where the display is now (compass degrees, elevation)
    private boolean placed, dragging;
    private int hovered = NONE;
    private String hintText = "";

    private DynamicTexture texA, texB;
    private boolean aIsCurrent, hasCur, hasPrev;
    private float artFade = 1f;

    private String trackKey = "";
    private String[] cur = {"", "", ""}, prev = {"", "", ""};
    private float textFade = 1f;

    SkybeatStage(Skybeat mod) { this.mod = mod; }

    void reset() {
        alpha = 0;
        hovered = NONE;
        hint = 0;
    }

    boolean visible() { return alpha > 0.6f; }

    void pulse(int id) { pulse[id] = 1f; }

    // ------------------------------------------------------------------ album art + palette

    void setArt(BufferedImage src) {
        int[] px = square(src);
        float[][] pal = palette(px);
        float[][] others = new float[pal.length - 1][];
        System.arraycopy(pal, 1, others, 0, others.length);
        mod.usePalette(pal[0], others);
        if (texA == null) {
            texA = new DynamicTexture(TEX, TEX);
            texB = new DynamicTexture(TEX, TEX);
        }
        DynamicTexture next = aIsCurrent ? texB : texA;
        System.arraycopy(px, 0, next.getTextureData(), 0, px.length);
        next.updateDynamicTexture();
        aIsCurrent = !aIsCurrent;
        hasPrev = hasCur;
        hasCur = true;
        artFade = 0f;
    }

    /** Centre square of the cover, scaled to TEX x TEX in halving steps so it stays clean. */
    private static int[] square(BufferedImage src) {
        int s = Math.min(src.getWidth(), src.getHeight());
        BufferedImage img = src.getSubimage((src.getWidth() - s) / 2, (src.getHeight() - s) / 2, s, s);
        int size = s;
        while (true) {
            int next = Math.max(TEX, size / 2);
            if (size <= TEX) next = TEX;
            BufferedImage out = new BufferedImage(next, next, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(img, 0, 0, next, next, null);
            g.dispose();
            img = out;
            size = next;
            if (size == TEX) break;
        }
        int[] px = img.getRGB(0, 0, TEX, TEX, null, 0, TEX);
        for (int i = 0; i < px.length; i++) px[i] |= 0xFF000000;
        return px;
    }

    /** The cover's dominant colourful hue first, then up to three other distinct hues, 0..1 RGB. */
    private static float[][] palette(int[] px) {
        int bins = 18;
        float[] score = new float[bins], wsum = new float[bins];
        float[][] sum = new float[bins][3];
        float[] all = new float[3];
        float[] hsb = new float[3];
        int n = 0;
        for (int y = 4; y < TEX; y += 8) {
            for (int x = 4; x < TEX; x += 8) {
                int c = px[y * TEX + x];
                int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                all[0] += r; all[1] += g; all[2] += b;
                n++;
                Color.RGBtoHSB(r, g, b, hsb);
                if (hsb[1] < 0.2f || hsb[2] < 0.16f) continue;
                int bin = Math.min(bins - 1, (int) (hsb[0] * bins));
                float w = (0.25f + hsb[1]) * (0.25f + hsb[2]);
                score[bin] += w;
                wsum[bin] += w;
                sum[bin][0] += r * w; sum[bin][1] += g * w; sum[bin][2] += b * w;
            }
        }
        int best = -1;
        float bestScore = 0;
        for (int i = 0; i < bins; i++) {
            float s = score[i] + 0.5f * (score[(i + bins - 1) % bins] + score[(i + 1) % bins]);
            if (s > bestScore) { bestScore = s; best = i; }
        }
        if (best < 0 || bestScore / n < 0.06f) {          // black-and-white cover: use its overall tone
            return new float[][]{{all[0] / n / 255f, all[1] / n / 255f, all[2] / n / 255f}};
        }
        // the main colour, then up to three more hues that are clearly different from those already picked
        java.util.List<float[]> out = new java.util.ArrayList<float[]>();
        java.util.List<Integer> used = new java.util.ArrayList<Integer>();
        out.add(avg(sum[best], wsum[best]));
        used.add(best);
        while (out.size() < 4) {
            int pick = -1;
            float pickScore = score[best] * 0.08f;
            for (int i = 0; i < bins; i++) {
                boolean far = true;
                for (int u : used) if (Math.min(Math.abs(i - u), bins - Math.abs(i - u)) < 2) far = false;
                if (far && score[i] > pickScore) { pickScore = score[i]; pick = i; }
            }
            if (pick < 0) break;
            out.add(avg(sum[pick], wsum[pick]));
            used.add(pick);
        }
        return out.toArray(new float[out.size()][]);
    }

    private static float[] avg(float[] s, float w) {
        return new float[]{s[0] / w / 255f, s[1] / w / 255f, s[2] / w / 255f};
    }

    // ------------------------------------------------------------------ animation

    void frame(float dt) {
        this.dt = dt;
        time += dt;
        NowPlaying.Track t = NowPlaying.track();
        boolean show = mc.theWorld != null && (mod.ownSun() || mod.player.on() && (t != null || NowPlaying.error() != null));
        alpha = approach(alpha, show ? 1f : 0f, 0.35f);
        if (t != null) {
            String key = t.app + ":" + t.id + ":" + t.title;
            if (!key.equals(trackKey)) {
                trackKey = key;
                prev = cur;
                cur = new String[]{t.title, t.artist, t.album};
                textFade = prev[0].isEmpty() ? 1f : 0f;
            }
        }
        textFade = Math.min(1f, textFade + dt / 0.7f);
        artFade = Math.min(1f, artFade + dt / 1.1f);

        boolean playing = t != null && t.playing();
        long now = System.nanoTime();
        if (hovered != NONE) lookedAt = now;
        boolean out = mod.player.on() && (t != null || NowPlaying.error() != null) && (mod.folds.is("Always") || lookedAt != 0 && now - lookedAt < 600_000_000L);
        open = approach(open, out ? 1f : 0f, out ? 0.12f : 0.2f);
        if (out && open > 0.995f) open = 1f;
        colX = mod.sunSky() ? 126 : mod.vinyl.on() && t != null ? AX + ART / 2f + DISC_OUT + DISC_R + 11 : 152;
        colW = COL_R - colX;
        midX = colX + colW / 2f;
        discOut = approach(discOut, playing ? 1f : 0.25f, 0.45f);
        discSpeed = approach(discSpeed, playing ? 1f : 0f, 0.6f);
        discAngle = (discAngle + discSpeed * dt * 200f) % 360f;     // about 33 rpm
        for (int i = 0; i < eq.length; i++) {
            float target = playing
                    ? 0.22f + 0.78f * Math.abs((float) Math.sin(time * (4.7f + i * 1.9f) + i * 1.3f))
                            * (0.55f + 0.45f * Math.abs((float) Math.sin(time * 1.1f + i * 2.1f)))
                    : 0.16f;
            eq[i] = approach(eq[i], target, 0.07f);
        }
        for (int i = 0; i < hover.length; i++) {
            hover[i] = approach(hover[i], hovered == i ? 1f : 0f, 0.08f);
            pulse[i] = Math.max(0f, pulse[i] - dt * 3f);
        }
        hint = approach(hint, hovered != NONE || dragging ? 1f : 0f, 0.1f);
        place();
    }

    /** Moves the display toward where it belongs: overhead (turning with you), its fixed spot, or the crosshair while dragging. */
    private void place() {
        Entity view = mc.getRenderViewEntity();
        if (dragging && (view == null || mc.currentScreen != null || !org.lwjgl.input.Mouse.isButtonDown(1))) endDrag();
        float az, el, tau;
        if (dragging) {
            az = view.rotationYaw + 180f;
            el = Skybeat.clamp(-view.rotationPitch, 10f, 90f);
            tau = 0.06f;
        } else if (mod.position.is("Overhead")) {
            az = view != null ? view.rotationYaw + 180f : curAz;
            el = mod.height.getFloat();
            tau = 0.35f;
        } else {
            az = mod.azimuth.getFloat();
            el = mod.height.getFloat();
            tau = 0.3f;
        }
        if (!placed) {
            curAz = az;
            curEl = el;
            placed = view != null;
            return;
        }
        float k = 1f - (float) Math.exp(-dt / tau);
        float d = ((az - curAz) % 360f + 540f) % 360f - 180f;         // shortest way round
        curAz = ((curAz + d * k) % 360f + 360f) % 360f;
        curEl += (el - curEl) * k;
    }

    boolean dragging() { return dragging; }

    void beginDrag() { dragging = true; }

    /** Ends a drag and saves the new spot. True if a drag was running (the release is then ours too). */
    boolean endDrag() {
        if (!dragging) return false;
        dragging = false;
        mod.savePosition(curAz, curEl);
        return true;
    }

    private float approach(float cur, float target, float tau) {
        return cur + (target - cur) * (1f - (float) Math.exp(-dt / tau));
    }

    // ------------------------------------------------------------------ placement + hit testing

    private float scale() { return UNIT * mod.size.getFloat() / 100f * (mod.sunSky() ? 1.5f : 1f); }

    float azimuth() { return curAz; }

    float elevation() { return curEl; }

    float alpha() { return alpha; }

    /** Where a look direction meets the card, in layout units, or null if it points away. */
    float[] toPanel(Vec3 look) {
        double phi = Math.toRadians(-azimuth()), e = Math.toRadians(curEl);
        double sp = Math.sin(phi), cp = Math.cos(phi), se = Math.sin(e), ce = Math.cos(e);
        double[] xl = {cp, 0, -sp}, yl = {sp * se, ce, cp * se}, zl = {sp * ce, -se, cp * ce};
        double dz = look.xCoord * zl[0] + look.yCoord * zl[1] + look.zCoord * zl[2];
        if (dz > -1e-3) return null;
        double t = -D / dz;
        double qx = look.xCoord * t, qy = look.yCoord * t, qz = look.zCoord * t;
        double lx = qx * xl[0] + qy * xl[1] + qz * xl[2], ly = qx * yl[0] + qy * yl[1] + qz * yl[2];
        float s = scale();
        return new float[]{(float) (lx / s + pivot()), (float) (-ly / s + H / 2f)};
    }

    /** The part of the card that points at its spot in the sky: the sun, the closed cover, or the middle of the open card. */
    private float pivot() {
        if (mod.sunSky()) return MX;
        float shut = mod.vinyl.on() ? MX + discOut * DISC_OUT / 2f : MX;
        return shut + (W / 2f - shut) * ease(open);
    }

    /** The sun's size in the sky, degrees. */
    float sunRadius() { return (float) Math.toDegrees(Math.atan(SUN_R * mod.pulse() * scale() / D)); }

    int hit(float[] p) {
        if (p == null) return NONE;
        float x = p[0], y = p[1];
        if (open < 0.6f) {
            float right = mod.vinyl.on() && !mod.sunSky() ? MX + discOut * DISC_OUT + DISC_R : AX + ART;
            return mod.sunSky() ? dist(x, y, MX, MY) <= SUN_R + 5 ? BODY : NONE
                    : x >= AX - 6 && x <= right + 6 && y >= AY - 6 && y <= AY + ART + 6 ? BODY : NONE;
        }
        if (dist(x, y, midX, CY) <= 14) return PLAY;
        if (dist(x, y, midX - GAP, CY) <= 12) return PREV;
        if (dist(x, y, midX + GAP, CY) <= 12) return NEXT;
        if (x >= colX - 3 && x <= COL_R + 3 && y >= BAR_Y - 6 && y <= BAR_Y + 8) return BAR;
        if (x >= AX - 6 && x <= COL_R + 6 && y >= AY - 6 && y <= AY + ART + 6) return BODY;
        return NONE;
    }

    float barFraction(float[] p) { return p == null ? 0 : Skybeat.clamp((p[0] - colX) / colW, 0, 1); }

    private static float dist(float x, float y, float cx, float cy) {
        return (float) Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy));
    }

    // ------------------------------------------------------------------ render

    void render(final float pt) {
        if (alpha < 0.004f) return;
        // a smaller world (Retina "Menus only") is stretched first, so the text stays sharp
        if (!cardBroken && com.sunclient.util.WorldResolution.later(new Runnable() { public void run() { render(pt); } })) return;
        Entity view = mc.getRenderViewEntity();
        if (view == null) return;
        NowPlaying.Track t = NowPlaying.track();

        hovered = NONE;
        if (!dragging && mc.currentScreen == null && mod.skyInView
                && (mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.MISS)) {
            float[] p = toPanel(view.getLook(pt));
            hovered = hit(p);
            if (t == null && hovered != BODY && hovered != PLAY) hovered = NONE;
            if (hovered == BAR) barPointer = barFraction(p);
            if (hovered != NONE) hintText = label(hovered, t);
        }
        if (dragging) {
            hovered = BODY;
            hintText = "Scroll to resize, release to place";
        }

        float s = scale();
        GlStateManager.pushMatrix();
        GlStateManager.rotate(-azimuth(), 0, 1, 0);
        GlStateManager.rotate(curEl, 1, 0, 0);
        GlStateManager.translate(0, 0, -D);
        GlStateManager.rotate(180, 1, 0, 0);
        GlStateManager.scale(s, s, s);
        GlStateManager.translate(-pivot(), -H / 2f, 0);

        float zoomWas = TTF.screenZoom;
        TTF.screenZoom = textZoom(s);
        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        GlStateManager.shadeModel(GL11.GL_SMOOTH); GL11.glShadeModel(GL11.GL_SMOOTH);   // direct too: the cache can be stale (OptiFine)
        try {
            if (!cachedCard(t, s)) draw(t);
        } finally {
            TTF.screenZoom = zoomWas;
            GlStateManager.shadeModel(GL11.GL_FLAT);
            GlStateManager.enableCull();
            GlStateManager.depthMask(true);
            GlStateManager.enableDepth();
            GlStateManager.enableTexture2D();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(516, 0.1f);
            GlStateManager.enableFog();
            GlStateManager.color(1f, 1f, 1f, 1f);
            GlStateManager.popMatrix();
        }
    }


    // ------------------------------------------------------------------ card cache

    /** Space around the card that shadows / the hint can use, in card units. */
    private static final float M = 24;
    private int cardFbo = -1, cardTex = -1, cardW, cardH;
    private long cardAt;
    private boolean cardBroken;

    /**
     * Draws the card from an off-screen texture that is re-rendered 30 times a second at ~1.25x the card's
     * on-screen pixel density, instead of redrawing every shape and glyph each frame (was ~12% of a frame
     * looking at the sky). False if framebuffers aren't available (the caller then draws directly).
     */
    private boolean cachedCard(NowPlaying.Track t, float s) {
        if (cardBroken || !net.minecraft.client.renderer.OpenGlHelper.framebufferSupported) return false;
        float fov = mc.gameSettings.fovSetting;
        float pxPerUnit = mc.displayHeight / (2f * D * (float) Math.tan(Math.toRadians(fov / 2f))) * s;
        float k = Math.max(1.5f, Math.min(6f, Math.round(pxPerUnit * 1.25f * 2f) / 2f));
        int tw = Math.round((W + 2 * M) * k), th = Math.round((H + 2 * M) * k);
        long now = System.nanoTime();
        boolean fresh = false;
        if (cardFbo < 0 || tw != cardW || th != cardH) {
            if (!createCard(tw, th)) { cardBroken = true; return false; }
            fresh = true;
        }
        if (fresh || now - cardAt > 33_000_000L) {
            cardAt = now;
            int previous = GL11.glGetInteger(org.lwjgl.opengl.EXTFramebufferObject.GL_FRAMEBUFFER_BINDING_EXT);
            net.minecraft.client.renderer.OpenGlHelper.glBindFramebuffer(net.minecraft.client.renderer.OpenGlHelper.GL_FRAMEBUFFER, cardFbo);
            GlStateManager.viewport(0, 0, cardW, cardH);
            GlStateManager.clearColor(0f, 0f, 0f, 0f);
            GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT);
            GlStateManager.matrixMode(GL11.GL_PROJECTION);
            GlStateManager.pushMatrix();
            GlStateManager.loadIdentity();
            GlStateManager.ortho(-M, W + M, H + M, -M, -1000, 1000);
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.pushMatrix();
            GlStateManager.loadIdentity();
            float zoomWas = TTF.screenZoom;
            TTF.screenZoom = k / new ScaledResolution(mc).getScaleFactor();
            try {
                draw(t);
            } finally {
                TTF.screenZoom = zoomWas;
                GlStateManager.matrixMode(GL11.GL_PROJECTION);
                GlStateManager.popMatrix();
                GlStateManager.matrixMode(GL11.GL_MODELVIEW);
                GlStateManager.popMatrix();
                net.minecraft.client.renderer.OpenGlHelper.glBindFramebuffer(net.minecraft.client.renderer.OpenGlHelper.GL_FRAMEBUFFER, previous);
                GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight);
            }
        }
        // the cache holds premultiplied colour (Sun draws with 770,771,1,771 into a cleared buffer)
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(cardTex);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableAlpha();
        GlStateManager.resetColor();
        GlStateManager.color(1f, 1f, 1f, 1f);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(-M, H + M, 0).tex(0, 0).endVertex();
        wr.pos(W + M, H + M, 0).tex(1, 0).endVertex();
        wr.pos(W + M, -M, 0).tex(1, 1).endVertex();
        wr.pos(-M, -M, 0).tex(0, 1).endVertex();
        com.sunclient.util.WorldResolution.shade(com.sunclient.util.WorldResolution.SKY);
        tess.draw();
        com.sunclient.util.WorldResolution.shaded();
        return true;
    }

    private boolean createCard(int w, int h) {
        if (cardFbo >= 0) net.minecraft.client.renderer.OpenGlHelper.glDeleteFramebuffers(cardFbo);
        if (cardTex >= 0) GL11.glDeleteTextures(cardTex);
        cardW = w;
        cardH = h;
        cardFbo = net.minecraft.client.renderer.OpenGlHelper.glGenFramebuffers();
        cardTex = GL11.glGenTextures();
        GlStateManager.bindTexture(cardTex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
        int previous = GL11.glGetInteger(org.lwjgl.opengl.EXTFramebufferObject.GL_FRAMEBUFFER_BINDING_EXT);
        net.minecraft.client.renderer.OpenGlHelper.glBindFramebuffer(net.minecraft.client.renderer.OpenGlHelper.GL_FRAMEBUFFER, cardFbo);
        net.minecraft.client.renderer.OpenGlHelper.glFramebufferTexture2D(net.minecraft.client.renderer.OpenGlHelper.GL_FRAMEBUFFER,
                net.minecraft.client.renderer.OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, cardTex, 0);
        int status = net.minecraft.client.renderer.OpenGlHelper.glCheckFramebufferStatus(net.minecraft.client.renderer.OpenGlHelper.GL_FRAMEBUFFER);
        net.minecraft.client.renderer.OpenGlHelper.glBindFramebuffer(net.minecraft.client.renderer.OpenGlHelper.GL_FRAMEBUFFER, previous);
        return status == net.minecraft.client.renderer.OpenGlHelper.GL_FRAMEBUFFER_COMPLETE;
    }

    /** Rasterise the card's text at about the pixel density it lands on screen. */
    private float textZoom(float s) {
        float fov = mc.gameSettings.fovSetting;
        float pxPerUnit = mc.displayHeight / (2f * D * (float) Math.tan(Math.toRadians(fov / 2f))) * s;
        float z = pxPerUnit / new ScaledResolution(mc).getScaleFactor();
        return z <= 1.25f ? 1f : z <= 1.75f ? 1.5f : 2f;
    }

    private String label(int id, NowPlaying.Track t) {
        boolean seek = mod.arrows.is("Seek 10 s");
        if (id == BODY) return "Hold to drag";
        if (t == null) return "Play";
        switch (id) {
            case PREV: return seek ? "Rewind 10 s" : "Previous";
            case PLAY: return t.playing() ? "Pause" : "Play";
            case NEXT: return seek ? "Forward 10 s" : "Next";
            case BAR: return "Seek to " + clock(barPointer * t.duration);
            default: return "";
        }
    }

    private void draw(NowPlaying.Track t) {
        float a = alpha;
        float big = mod.pulse();
        GlStateManager.pushMatrix();
        GlStateManager.translate(MX, MY, 0);
        GlStateManager.scale(big, big, 1);
        GlStateManager.translate(-MX, -MY, 0);
        try {
            if (mod.sunSky()) drawSun(a);
            else drawCover(a);
        } finally { GlStateManager.popMatrix(); }

        // everything beside the cover: a soft drop shadow pass first so it reads on any sky colour
        // it slides out of the cover when you look at it
        if (open > 0.01f && (t != null || NowPlaying.error() != null)) {
            float o = a * ease(open), dx = (ease(open) - 1f) * 28f;
            GlStateManager.pushMatrix();
            GlStateManager.translate(dx + 0.7f, 0.9f, 0);
            shadow = true;
            try {
                content(t, o);
            } finally {
                shadow = false;
            }
            GlStateManager.translate(-0.7f, -0.9f, 0);
            try { content(t, o); } finally { GlStateManager.popMatrix(); }
        }

        // "Right-click · Pause" under the display while aiming at it
        if (hint > 0.01f) {
            String s = "Right-click  ·  " + hintText;
            float tw = Text.width(s, 7f, Text.SEMIBOLD), pw = tw + 20, px = (mod.sunSky() ? MX + (W / 2f - MX) * ease(open) : pivot()) - pw / 2f, py = AY + ART + 12;
            fillRounded(px, py, pw, 16, 8, Skybeat.argb(new float[]{0, 0, 0}, 0.5f * hint * a));
            Text.draw(s, px + 10, py + (16 - Text.height(7f)) / 2f, 7f, Text.SEMIBOLD, white(hint * a));
        }
    }

    /** The square cover, with the record half behind it if you like. */
    private void drawCover(float a) {
        // vinyl sliding out from behind the cover (optional)
        if (mod.vinyl.on()) drawDisc(MX + discOut * DISC_OUT, MY, DISC_R, LABEL_R, a);

        // cover art with a soft shadow (cross-fades between songs)
        for (int i = 3; i >= 1; i--) {
            float g = i * 1.6f;
            fillRounded(AX - g + 1, AY - g + 2.5f, ART + g * 2, ART + g * 2, ART_R + g, Skybeat.argb(new float[]{0, 0, 0}, 0.1f * a));
        }
        if (!hasCur) {
            placeholder(a);
        } else {
            DynamicTexture now = aIsCurrent ? texA : texB, before = aIsCurrent ? texB : texA;
            if (artFade < 1f) {
                if (hasPrev) art(before, a);
                else placeholder(a * (1f - artFade));
            }
            art(now, a * ease(artFade));
        }
        strokeRounded(AX, AY, ART, ART, ART_R, 0.6f, Skybeat.argb(new float[]{1, 1, 1}, 0.14f * a));
    }

    /** The Rays sky's sun with the cover in it; the record fills it if the vinyl disc is on. The light around it is {@link com.sunclient.sky.SunRays}. */
    private void drawSun(float a) {
        disk(MX, MY, SUN_R, Skybeat.argb(Skybeat.mix(new float[]{1f, 0.90f, 0.70f}, mod.accent, 0.12f), a));
        disk(MX, MY, SUN_R - 1.6f, Skybeat.argb(new float[]{1f, 0.95f, 0.82f}, a));
        disk(MX, MY, SUN_R - 4f, Skybeat.argb(new float[]{1f, 0.985f, 0.93f}, a));
        if (NowPlaying.track() == null || !(hasCur)) return;
        if (mod.vinyl.on()) drawDisc(MX, MY, IN_R, IN_R * 0.62f, a);
        else {
            if (artFade < 1f && hasPrev) label((aIsCurrent ? texB : texA), MX, MY, IN_R, 0, a);
            label((aIsCurrent ? texA : texB), MX, MY, IN_R, 0, a * ease(artFade));
        }
        ring(MX, MY, IN_R, 1.2f, 0, 360, Skybeat.argb(new float[]{1f, 0.97f, 0.88f}, 0.75f * a));      // its light runs over the edge
        ring(MX, MY, IN_R - 1.6f, 2f, 0, 360, Skybeat.argb(new float[]{1f, 0.95f, 0.82f}, 0.22f * a));
    }

    private void content(NowPlaying.Track t, float a) {
        float[] acc = mod.accent;
        if (t == null && !com.sunclient.util.OS.isMac() && !com.sunclient.util.OS.isWindows()) {
            txt("Music needs macOS or Windows", colX, 30, 13, Text.BOLD, white(a));
            txt("Not on this system yet", colX, 48, 7.5f, Text.MEDIUM, white(0.85f * a));
            return;
        }
        if (t == null && com.sunclient.util.OS.isWindows()) {
            txt("Nothing playing", colX, 30, 13, Text.BOLD, white(a));
            txt("Play something in Spotify, a browser or any player", colX, 48, 7.5f, Text.MEDIUM, white(0.85f * a));
            return;
        }
        if (t == null && NowPlaying.error() == null) {
            txt("Nothing playing", colX, 30, 13, Text.BOLD, white(a));
            txt("Play something in Spotify, Music, a browser or any player", colX, 48, 7.5f, Text.MEDIUM, white(0.85f * a));
            return;
        }
        if (t == null) {
            txt("Allow music control", colX, 30, 13, Text.BOLD, white(a));
            txt("System Settings → Privacy & Security", colX, 48, 7.5f, Text.MEDIUM, white(0.85f * a));
            txt("→ Automation → Sun Client → Spotify / Music", colX, 59, 7.5f, Text.MEDIUM, white(0.85f * a));
            return;
        }
        boolean playing = t.playing();

        // eyebrow: equaliser + NOW PLAYING / PAUSED, source app on the right
        int accA = Skybeat.argb(acc, a);
        for (int i = 0; i < eq.length; i++) {
            float bh = 1.5f + 6.5f * eq[i];
            rect(colX + i * 3.1f, 23.2f - bh, 1.9f, bh, accA);
        }
        spaced(playing ? "NOW PLAYING" : "PAUSED", colX + 15, 16.6f, 6.2f, Text.BOLD, accA, 0.9f);
        String app = "Music".equals(t.app) ? "APPLE MUSIC" : t.app.toUpperCase();
        spacedRight(app, COL_R, 16.6f, 5.6f, Text.SEMIBOLD, white(0.6f * a), 0.8f);

        // title / artist / album, sliding when the song changes
        float f = ease(textFade);
        if (f < 1f) textBlock(prev, -f * 6f, a * (1f - f));
        textBlock(cur, (1f - f) * 6f, a * f);

        // progress
        double pos = NowPlaying.position();
        float frac = t.duration > 0 ? (float) (pos / t.duration) : 0;
        float hb = hover[BAR];
        float bh = 2.4f + hb * 0.8f;
        fillRounded(colX, BAR_Y, colW, bh, bh / 2f, white(0.3f * a));
        if (hb > 0.01f && barPointer > frac) fillRounded(colX, BAR_Y, colW * barPointer, bh, bh / 2f, white(0.25f * hb * a));
        fillRounded(colX, BAR_Y, Math.max(bh, colW * frac), bh, bh / 2f, accA);
        disk(colX + colW * frac, BAR_Y + bh / 2f, 2.3f + 1.6f * hb, white(a));
        txt(clock(pos), colX, BAR_Y + 6, 6.3f, Text.MEDIUM, white(0.75f * a));
        String left = "-" + clock(Math.max(0, t.duration - pos));
        txt(left, COL_R - Text.width(left, 6.3f, Text.MEDIUM), BAR_Y + 6, 6.3f, Text.MEDIUM, white(0.75f * a));

        drawControls(playing, a);
    }

    private void textBlock(String[] s, float dy, float a) {
        if (a <= 0.01f || s[0].isEmpty()) return;
        txt(Text.trim(s[0], colW, 15, Text.BOLD), colX, 27 + dy, 15, Text.BOLD, white(a));
        txt(Text.trim(s[1], colW, 9.5f, Text.MEDIUM), colX, 46.5f + dy, 9.5f, Text.MEDIUM, white(0.9f * a));
        txt(Text.trim(s[2], colW, 7.2f, Text.REGULAR), colX, 58.5f + dy, 7.2f, Text.REGULAR, white(0.7f * a));
    }

    private void drawControls(boolean playing, float a) {
        float[] acc = mod.accent;
        int ink = Skybeat.argb(Skybeat.mix(acc, new float[]{0, 0, 0}, 0.82f), a);

        // play / pause: white disc, ring when aimed at, a bump when clicked
        float hp = hover[PLAY], r = 11.5f + 1.3f * hp + 2.2f * pulse[PLAY];
        if (hp > 0.01f) ring(midX, CY, r + 3.2f, 1f, 0, 360, Skybeat.argb(acc, 0.7f * hp * a));
        disk(midX, CY, r, white(a));
        if (playing) {
            rect(midX - 4.3f, CY - 4.6f, 2.8f, 9.2f, ink);
            rect(midX + 1.5f, CY - 4.6f, 2.8f, 9.2f, ink);
        } else {
            tri(midX - 3f, CY - 5.4f, midX - 3f, CY + 5.4f, midX + 5.8f, CY, ink);
        }

        boolean seek = mod.arrows.is("Seek 10 s");
        for (int side = -1; side <= 1; side += 2) {
            int id = side < 0 ? PREV : NEXT;
            float x = midX + side * GAP, h = hover[id];
            if (h > 0.01f || pulse[id] > 0.01f) disk(x, CY, 10.5f + pulse[id] * 2f, white((0.14f * h + 0.25f * pulse[id]) * a));
            int c = white((0.72f + 0.28f * h) * a);
            float d = side;                                       // -1 points left, +1 right
            if (seek) {
                tri(x - d * 0.5f, CY - 4, x - d * 0.5f, CY + 4, x + d * 5.5f, CY, c);
                tri(x - d * 6.5f, CY - 4, x - d * 6.5f, CY + 4, x - d * 0.5f, CY, c);
            } else {
                tri(x - d * 3.8f, CY - 4.2f, x - d * 3.8f, CY + 4.2f, x + d * 3.4f, CY, c);
                rect(side > 0 ? x + 3.6f : x - 5.2f, CY - 4.2f, 1.6f, 8.4f, c);
            }
        }
    }

    private void drawDisc(float cx, float cy, float r, float in, float a) {
        disk(cx, cy, r, Skybeat.argb(new float[]{0.045f, 0.045f, 0.055f}, a));
        for (float g = r - 3; g > in + 1; g -= 3.6f) ring(cx, cy, g, 0.45f, 0, 360, white(0.055f * a));
        ring(cx, cy, r - 0.4f, 0.8f, 0, 360, white(0.09f * a));
        // light streaks and the label turn with the record
        float mid = (r + in) / 2f, band = r - in - 3;
        for (int i = 0; i < 2; i++) {
            ring(cx, cy, mid, band, discAngle + i * 180, 34, white(0.07f * a));
            ring(cx, cy, mid, band, discAngle + 9 + i * 180, 16, white(0.10f * a));
        }
        disk(cx, cy, in, Skybeat.argb(mod.accent, a));
        if (hasCur) label((aIsCurrent ? texA : texB), cx, cy, in - 1, discAngle, a);
        disk(cx, cy, 3.4f, Skybeat.argb(new float[]{0.045f, 0.045f, 0.055f}, a));
        disk(cx, cy, 1.5f, white(0.75f * a));
    }

    private void placeholder(float a) {
        if (a <= 0.01f) return;
        fillRounded(AX, AY, ART, ART, ART_R, Skybeat.argb(Skybeat.mix(mod.accent, new float[]{0, 0, 0}, 0.6f), a));
        int c = white(0.55f * a);
        disk(AX + 39, AY + 60, 7.5f, c);
        rect(AX + 44.8f, AY + 26, 2.2f, 34, c);
        tri(AX + 47f, AY + 26, AX + 47f, AY + 38, AX + 58f, AY + 32, c);
    }

    // ------------------------------------------------------------------ primitives (2D, any matrix)

    private static void prim() {
        GlStateManager.disableTexture2D();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
    }

    /** While true, everything is drawn as a soft black drop shadow instead of its colour. */
    private static boolean shadow;

    private static int shade(int c) {
        return shadow ? (Math.round(((c >>> 24) & 0xFF) * 0.45f) << 24) : c;
    }

    private static void txt(String s, float x, float y, float size, String weight, int c) {
        Text.draw(s, x, y, size, weight, shade(c));
    }

    private static WorldRenderer col(WorldRenderer wr, int c) {
        c = shade(c);
        return wr.color((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, (c >>> 24) & 0xFF);
    }

    /** Outline of a rounded rectangle as x,y pairs, clockwise from the top-left corner. */
    private static float[] path(float x, float y, float w, float h, float r) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
        int seg = 10;
        float[] p = new float[4 * (seg + 1) * 2];
        float[][] c = {{x + r, y + r, 180}, {x + w - r, y + r, 270}, {x + w - r, y + h - r, 0}, {x + r, y + h - r, 90}};
        int k = 0;
        for (float[] cc : c) {
            for (int i = 0; i <= seg; i++) {
                double an = Math.toRadians(cc[2] + 90.0 * i / seg);
                p[k++] = cc[0] + (float) Math.cos(an) * r;
                p[k++] = cc[1] + (float) Math.sin(an) * r;
            }
        }
        return p;
    }

    private static void fillRounded(float x, float y, float w, float h, float r, int c) { fillRounded(x, y, w, h, r, c, c); }

    private static void fillRounded(float x, float y, float w, float h, float r, int top, int bottom) {
        if (w <= 0 || h <= 0 || ((top | bottom) >>> 24) == 0) return;
        prim();
        float[] p = path(x, y, w, h, r);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        col(wr.pos(x + w / 2f, y + h / 2f, 0), RenderUtil.lerpColor(top, bottom, 0.5f)).endVertex();
        for (int i = 0; i <= p.length; i += 2) {
            int j = i % p.length;
            col(wr.pos(p[j], p[j + 1], 0), RenderUtil.lerpColor(top, bottom, (p[j + 1] - y) / h)).endVertex();
        }
        tess.draw();
    }

    private static void strokeRounded(float x, float y, float w, float h, float r, float t, int c) {
        if ((c >>> 24) == 0) return;
        prim();
        float[] o = path(x, y, w, h, r), in = path(x + t, y + t, w - 2 * t, h - 2 * t, Math.max(0, r - t));
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i <= o.length; i += 2) {
            int j = i % o.length;
            col(wr.pos(o[j], o[j + 1], 0), c).endVertex();
            col(wr.pos(in[j], in[j + 1], 0), c).endVertex();
        }
        tess.draw();
    }

    private static void rect(float x, float y, float w, float h, int c) {
        if ((c >>> 24) == 0) return;
        prim();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        col(wr.pos(x, y + h, 0), c).endVertex();
        col(wr.pos(x + w, y + h, 0), c).endVertex();
        col(wr.pos(x + w, y, 0), c).endVertex();
        col(wr.pos(x, y, 0), c).endVertex();
        tess.draw();
    }

    private static void tri(float x1, float y1, float x2, float y2, float x3, float y3, int c) {
        if ((c >>> 24) == 0) return;
        prim();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        col(wr.pos(x1, y1, 0), c).endVertex();
        col(wr.pos(x2, y2, 0), c).endVertex();
        col(wr.pos(x3, y3, 0), c).endVertex();
        tess.draw();
    }

    private static void disk(float cx, float cy, float r, int c) {
        if ((c >>> 24) == 0) return;
        prim();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        col(wr.pos(cx, cy, 0), c).endVertex();
        int seg = 48;
        for (int i = 0; i <= seg; i++) {
            double an = Math.PI * 2 * i / seg;
            col(wr.pos(cx + Math.cos(an) * r, cy + Math.sin(an) * r, 0), c).endVertex();
        }
        tess.draw();
    }

    /** Ring segment centred on radius r, thickness t; angles in degrees, clockwise on screen. */
    private static void ring(float cx, float cy, float r, float t, float start, float sweep, int c) {
        if ((c >>> 24) == 0) return;
        prim();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        int seg = Math.max(8, (int) (Math.abs(sweep) / 6));
        float ri = r - t / 2f, ro = r + t / 2f;
        for (int i = 0; i <= seg; i++) {
            double an = Math.toRadians(start + sweep * i / seg);
            double co = Math.cos(an), si = Math.sin(an);
            col(wr.pos(cx + co * ro, cy + si * ro, 0), c).endVertex();
            col(wr.pos(cx + co * ri, cy + si * ri, 0), c).endVertex();
        }
        tess.draw();
    }

    /** Album art with rounded corners. */
    private static void art(DynamicTexture tex, float a) {
        if (a <= 0.01f) return;
        GlStateManager.enableTexture2D();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.bindTexture(tex.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        float[] p = path(AX, AY, ART, ART, ART_R);
        int ai = Math.round(Skybeat.clamp(a, 0, 1) * 255);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_TEX_COLOR);
        wr.pos(AX + ART / 2f, AY + ART / 2f, 0).tex(0.5, 0.5).color(255, 255, 255, ai).endVertex();
        for (int i = 0; i <= p.length; i += 2) {
            int j = i % p.length;
            wr.pos(p[j], p[j + 1], 0).tex((p[j] - AX) / ART, (p[j + 1] - AY) / ART).color(255, 255, 255, ai).endVertex();
        }
        tess.draw();
        GlStateManager.disableTexture2D();
    }

    /** The cover, round: the record's label (turned with it) or the inside of the sun. */
    private void label(DynamicTexture tex, float cx, float cy, float r, float turn, float a) {
        if (a <= 0.01f) return;
        GlStateManager.enableTexture2D();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.bindTexture(tex.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        int ai = Math.round(Skybeat.clamp(a, 0, 1) * 255);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_TEX_COLOR);
        wr.pos(cx, cy, 0).tex(0.5, 0.5).color(255, 255, 255, ai).endVertex();
        for (int i = 0; i <= 48; i++) {
            double t = Math.PI * 2 * i / 48, on = t + Math.toRadians(turn);
            wr.pos(cx + Math.cos(on) * r, cy + Math.sin(on) * r, 0).tex(0.5 + Math.cos(t) * 0.5, 0.5 + Math.sin(t) * 0.5)
                    .color(255, 255, 255, ai).endVertex();
        }
        tess.draw();
        GlStateManager.disableTexture2D();
    }

    // ------------------------------------------------------------------ text helpers

    private static void spaced(String s, float x, float y, float size, String weight, int c, float spacing) {
        for (int i = 0; i < s.length(); i++) {
            String ch = String.valueOf(s.charAt(i));
            txt(ch, x, y, size, weight, c);
            x += Text.width(ch, size, weight) + spacing;
        }
    }

    private static void spacedRight(String s, float right, float y, float size, String weight, int c, float spacing) {
        float w = 0;
        for (int i = 0; i < s.length(); i++) w += Text.width(String.valueOf(s.charAt(i)), size, weight) + spacing;
        spaced(s, right - w + spacing, y, size, weight, c, spacing);
    }

    private static int white(float a) { return (Math.round(Skybeat.clamp(a, 0, 1) * 255) << 24) | 0xFFFFFF; }

    private static float ease(float t) { return t * t * (3f - 2f * t); }

    private static String clock(double seconds) {
        int s = (int) Math.round(seconds);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }
}

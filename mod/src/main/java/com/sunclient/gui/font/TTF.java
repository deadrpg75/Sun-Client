package com.sunclient.gui.font;

import com.sunclient.SunClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Anti-aliased TrueType text for the Sun menus. Glyphs are rasterised at the real pixel size
 * (GUI size x GUI scale), so text stays sharp at any GUI scale, and the atlas is rebuilt when the
 * scale changes. Sizes are given in GUI units, like the vanilla 9-unit font.
 */
public final class TTF {
    private static final String CHARS;
    static {
        StringBuilder b = new StringBuilder();
        for (char c = 32; c < 127; c++) b.append(c);
        for (char c = 160; c < 383; c++) b.append(c);          // Latin-1 and Latin Extended-A (é, ñ, ü, ł …)
        b.append("·•—–…←→↑↓↔↕✓✕×°©⚙≡");
        CHARS = b.toString();
    }
    private static final Map<String, Font> BASE = new HashMap<String, Font>();
    private static final Map<String, TTF> CACHE = new HashMap<String, TTF>();

    private final String weight;
    private final float size;
    private final float zoom;
    private float builtFor = -1;
    private DynamicTexture texture;
    private final Map<Character, float[]> glyphs = new HashMap<Character, float[]>(); // u0 v0 u1 v1 w h advance (px)
    private float ascent, lineHeight, scale;

    private TTF(String weight, float size, float zoom) {
        this.weight = weight;
        this.size = size;
        this.zoom = zoom;
    }

    /**
     * Extra magnification applied by a screen that draws itself under a GL scale (the title screen fits
     * its layout to the window this way). Glyphs are rasterised for it, so zoomed text stays pixel-sharp.
     * Screens that set it must put it back to 1.
     */
    public static float screenZoom = 1f;

    public static TTF get(String weight, float size) {
        float z = screenZoom > 1f ? Math.round(screenZoom * 4f) / 4f : Math.max(0.25f, Math.round(screenZoom * 64f) / 64f);
        size = Math.max(0.1f, Math.round(size * 10f) / 10f);      // every size is its own atlas: an animated size must not make endless ones
        String key = weight + "@" + size + "x" + z;
        TTF f = CACHE.get(key);
        if (f == null) CACHE.put(key, f = new TTF(weight, size, z));
        return f;
    }

    private static Font base(String weight) {
        Font f = BASE.get(weight);
        if (f != null) return f;
        // "Sora-Light" / "Sora-SemiBold": Sun Client's display face; anything else is an Inter weight
        String file = weight.startsWith("Sora") ? weight : "Inter-" + weight;
        InputStream in = TTF.class.getResourceAsStream("/assets/sun/fonts/" + file + ".ttf");
        try {
            f = Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (Exception e) {
            SunClient.LOG.warn("Could not load Inter-{}, using SansSerif", weight, e);
            f = new Font("SansSerif", Font.PLAIN, 12);
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) {}
        }
        BASE.put(weight, f);
        return f;
    }

    private void ensure() {
        float sf = new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor() * zoom;
        if (sf == builtFor && texture != null) return;
        if (texture != null) texture.deleteGlTexture();
        builtFor = sf;
        scale = sf;
        glyphs.clear();

        Font font = base(weight).deriveFont(size * sf);
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        hints(pg);
        pg.setFont(font);
        FontMetrics fm = pg.getFontMetrics();
        int pad = 2;
        int cellH = fm.getAscent() + fm.getDescent() + pad * 2;
        ascent = fm.getAscent();
        lineHeight = fm.getAscent() + fm.getDescent();

        int atlasW = 1024, x = 0, y = 0;
        int[][] pos = new int[CHARS.length()][];
        for (int i = 0; i < CHARS.length(); i++) {
            int w = Math.max(1, fm.charWidth(CHARS.charAt(i))) + pad * 2;
            if (x + w > atlasW) { x = 0; y += cellH; }
            pos[i] = new int[]{x, y, w};
            x += w;
        }
        int atlasH = 1;
        while (atlasH < y + cellH) atlasH <<= 1;
        pg.dispose();

        BufferedImage img = new BufferedImage(atlasW, atlasH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        hints(g);
        g.setFont(font);
        g.setColor(Color.WHITE);
        for (int i = 0; i < CHARS.length(); i++) {
            char c = CHARS.charAt(i);
            int[] p = pos[i];
            g.drawString(String.valueOf(c), p[0] + pad, p[1] + pad + fm.getAscent());
            glyphs.put(c, new float[]{(float) p[0] / atlasW, (float) p[1] / atlasH, (float) (p[0] + p[2]) / atlasW,
                    (float) (p[1] + cellH) / atlasH, p[2], cellH, fm.charWidth(c), pad});
        }
        g.dispose();
        texture = new DynamicTexture(img);
        GlStateManager.bindTexture(texture.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }

    private static void hints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    /** Width in GUI units. */
    public float width(String s) {
        ensure();
        float w = 0;
        for (int i = 0; i < s.length(); i++) {
            float[] gl = glyph(s.charAt(i));
            if (gl != null) w += gl[6];
        }
        return w / scale;
    }

    /** Distance from the top of the line box to the baseline, in GUI units. */
    public float ascent() {
        ensure();
        return ascent / scale;
    }

    /** True if every character has a glyph (otherwise callers fall back to Minecraft's font). */
    public boolean canDisplay(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§') { i++; continue; }
            if (CHARS.indexOf(c) < 0) return false;
        }
        return true;
    }

    /** Height of a line (ascent + descent) in GUI units. */
    public float height() {
        ensure();
        return lineHeight / scale;
    }

    private float[] glyph(char c) {
        float[] g = glyphs.get(c);
        return g != null ? g : glyphs.get('?');
    }

    /** Draws {@code s} with its line box's top-left at (x, y). Returns the width drawn. */
    public float draw(String s, float x, float y, int argb) {
        if (s == null || s.isEmpty()) return 0;
        ensure();
        float a = ((argb >>> 24) & 0xFF) / 255f;
        if (a <= 0.01f) return 0;
        GlStateManager.enableBlend();
        GlStateManager.enableTexture2D();
        GL11.glEnable(GL11.GL_TEXTURE_2D);           // the cache can be stale (see RenderUtil.begin)
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.color(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f, a);
        GlStateManager.bindTexture(texture.getGlTextureId());

        // snap the start to the pixel grid so glyphs aren't resampled
        float px = Math.round(x * scale), py = Math.round(y * scale);
        GlStateManager.pushMatrix();
        GlStateManager.scale(1f / scale, 1f / scale, 1f);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        float cx = px;
        for (int i = 0; i < s.length(); i++) {
            float[] g = glyph(s.charAt(i));
            if (g == null) continue;
            float gx = cx - g[7], gy = py - g[7];
            wr.pos(gx, gy + g[5], 0).tex(g[0], g[3]).endVertex();
            wr.pos(gx + g[4], gy + g[5], 0).tex(g[2], g[3]).endVertex();
            wr.pos(gx + g[4], gy, 0).tex(g[2], g[1]).endVertex();
            wr.pos(gx, gy, 0).tex(g[0], g[1]).endVertex();
            cx += g[6];
        }
        tess.draw();
        GlStateManager.popMatrix();
        GlStateManager.enableAlpha();
        GlStateManager.color(1f, 1f, 1f, 1f);
        return (cx - px) / scale;
    }

    public void drawCentered(String s, float cx, float y, int argb) { draw(s, cx - width(s) / 2f, y, argb); }

    public void drawRight(String s, float right, float y, int argb) { draw(s, right - width(s), y, argb); }

    /** Cuts {@code s} with "…" so it fits {@code max} GUI units. */
    public String trim(String s, float max) {
        if (s == null) return "";
        if (width(s) <= max) return s;
        while (s.length() > 1 && width(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s.trim() + "…";
    }

    /** Word-wraps {@code s} to lines no wider than {@code max}. */
    public java.util.List<String> wrap(String s, float max) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        if (s == null) return out;
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (width(next) > max && line.length() > 0) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    // ------------------------------------------------------------------ shared sizes

    public static TTF regular(float size) { return get("Regular", size); }
    public static TTF medium(float size) { return get("Medium", size); }
    public static TTF semibold(float size) { return get("SemiBold", size); }
    public static TTF bold(float size) { return get("Bold", size); }
}

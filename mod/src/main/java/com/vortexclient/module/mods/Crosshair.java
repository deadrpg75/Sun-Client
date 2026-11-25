package com.vortexclient.module.mods;

import com.vortexclient.gui.CrosshairBuilderScreen;
import com.vortexclient.gui.RenderUtil;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.ActionSetting;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ColorSetting;
import com.vortexclient.module.setting.ModeSetting;
import com.vortexclient.module.setting.NumberSetting;
import com.vortexclient.module.setting.TextSetting;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Custom crosshair: line styles (cross, dot, circle, T, X, square) or a pixel-art design made in the
 * builder (8x8 up to 64x64). Drawn in real screen pixels so it's crisp at any GUI scale.
 */
public class Crosshair extends Module {
    public static final String[] STYLES = {"Pixel art", "Cross", "Cross + dot", "Dot", "Circle", "T", "X", "Square"};
    public static final int[] GRIDS = {8, 16, 32, 64};

    public final ModeSetting style = add(new ModeSetting("Style", STYLES));
    public final ColorSetting color = add(new ColorSetting("Color", 0xFFFFFFFF));
    public final NumberSetting opacity = add(new NumberSetting("Opacity", 100, 10, 100, 5, "%"));
    public final BoolSetting outline = add(new BoolSetting("Black outline", true));
    public final BoolSetting invert = add(new BoolSetting("Invert like vanilla", false));
    public final NumberSetting length = add(new NumberSetting("Length", 7, 1, 30, 1, "px"));
    public final NumberSetting gap = add(new NumberSetting("Gap", 3, 0, 20, 1, "px"));
    public final NumberSetting thickness = add(new NumberSetting("Thickness", 2, 1, 8, 1, "px"));
    public final NumberSetting pixelSize = add(new NumberSetting("Pixel art scale", 2, 1, 6, 1, "x"));
    public final TextSetting art = add(new TextSetting("Art", CrosshairArt.preset("Classic cross", 16).encode()));
    public final BoolSetting targetColor = add(new BoolSetting("Colour on target", false));
    public final ColorSetting target = add(new ColorSetting("Target colour", 0xFFFF4D4D));
    public final ModeSetting targets = add(new ModeSetting("Targets", "Players", "Players + mobs"));
    /** Saved crosshairs (JSON list of snapshots, see {@link #snapshot()}). Edited in the builder's Library tab. */
    public final TextSetting library = add(new TextSetting("Library", "[]"));
    public final ActionSetting builder = add(new ActionSetting("Builder, colours and library", "Open", new Runnable() {
        public void run() { mc.displayGuiScreen(new CrosshairBuilderScreen(mc.currentScreen, Crosshair.this)); }
    }));
    public final ActionSetting saveToLibrary = add(new ActionSetting("Save to library", "Save", new Runnable() {
        public void run() { saveToLibrary(null); }
    }));

    private CrosshairArt cached;
    private String cachedFor = "";

    public Crosshair() { super("Crosshair", "Custom crosshair with presets and a pixel-art builder", Category.HUD, false); }

    public CrosshairArt art() {
        if (!art.get().equals(cachedFor)) {
            cached = CrosshairArt.decode(art.get());
            cachedFor = art.get();
        }
        return cached;
    }

    /** Draws the crosshair centred on the screen. */
    public void render(ScaledResolution sr) {
        int sf = sr.getScaleFactor();
        float cx = mc.displayWidth / 2f, cy = mc.displayHeight / 2f;
        GlStateManager.pushMatrix();
        GlStateManager.scale(1f / sf, 1f / sf, 1f);          // draw in real pixels
        drawAt(cx, cy, 1f);
        GlStateManager.popMatrix();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    // ------------------------------------------------------------------ target colour

    /**
     * True while vanilla's own crosshair target is a player (or any living mob, if chosen). Vanilla only picks
     * an entity within hitting range, so this is the same "highlight on hover" other clients have.
     */
    public boolean onTarget() {
        if (!targetColor.on() || mc.objectMouseOver == null || mc.objectMouseOver.entityHit == null) return false;
        net.minecraft.entity.Entity e = mc.objectMouseOver.entityHit;
        if (e instanceof net.minecraft.entity.player.EntityPlayer) return true;
        return targets.is("Players + mobs") && e instanceof net.minecraft.entity.EntityLivingBase;
    }

    // ------------------------------------------------------------------ library

    private static final com.google.gson.Gson GSON = new com.google.gson.Gson();

    /** Everything that makes up the look, by setting id (the library stores these). */
    public java.util.Map<String, Object> snapshot() {
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<String, Object>();
        m.put("style", style.get());
        m.put("color", color.argb());
        m.put("opacity", opacity.get());
        m.put("outline", outline.on());
        m.put("invert", invert.on());
        m.put("length", length.get());
        m.put("gap", gap.get());
        m.put("thickness", thickness.get());
        m.put("pixelSize", pixelSize.get());
        m.put("art", art.get());
        return m;
    }

    public void apply(java.util.Map<String, Object> m) {
        try {
            if (m.get("style") != null) style.set(String.valueOf(m.get("style")));
            if (m.get("color") != null) color.set(((Number) m.get("color")).intValue());
            if (m.get("opacity") != null) opacity.set(((Number) m.get("opacity")).doubleValue());
            if (m.get("outline") != null) outline.set((Boolean) m.get("outline"));
            if (m.get("invert") != null) invert.set((Boolean) m.get("invert"));
            if (m.get("length") != null) length.set(((Number) m.get("length")).doubleValue());
            if (m.get("gap") != null) gap.set(((Number) m.get("gap")).doubleValue());
            if (m.get("thickness") != null) thickness.set(((Number) m.get("thickness")).doubleValue());
            if (m.get("pixelSize") != null) pixelSize.set(((Number) m.get("pixelSize")).doubleValue());
            if (m.get("art") != null) art.set(String.valueOf(m.get("art")));
        } catch (Exception ignored) {
            // a hand-edited or old entry: keep whatever applied
        }
    }

    @SuppressWarnings("unchecked")
    public java.util.List<java.util.Map<String, Object>> libraryEntries() {
        try {
            java.util.List<java.util.Map<String, Object>> l = GSON.fromJson(library.get(), java.util.List.class);
            return l != null ? l : new java.util.ArrayList<java.util.Map<String, Object>>();
        } catch (Exception e) {
            return new java.util.ArrayList<java.util.Map<String, Object>>();
        }
    }

    private void setLibrary(java.util.List<java.util.Map<String, Object>> l) {
        library.set(GSON.toJson(l));
        com.vortexclient.VortexClient.config.save(com.vortexclient.VortexClient.modules);
    }

    /** Saves the current look. {@code name} null = "Crosshair N". */
    public void saveToLibrary(String name) {
        java.util.List<java.util.Map<String, Object>> l = libraryEntries();
        java.util.Map<String, Object> m = snapshot();
        m.put("name", name != null ? name : "Crosshair " + (l.size() + 1));
        l.add(m);
        setLibrary(l);
    }

    /** Adds a ready-made entry (e.g. a resource pack's crosshair). Returns its index. */
    public int addToLibrary(java.util.Map<String, Object> entry) {
        java.util.List<java.util.Map<String, Object>> l = libraryEntries();
        l.add(entry);
        setLibrary(l);
        return l.size() - 1;
    }

    public void useFromLibrary(int i) {
        java.util.List<java.util.Map<String, Object>> l = libraryEntries();
        if (i < 0 || i >= l.size()) return;
        apply(l.get(i));
        if (!isEnabled()) setEnabled(true);
        com.vortexclient.VortexClient.config.save(com.vortexclient.VortexClient.modules);
    }

    public void deleteFromLibrary(int i) {
        java.util.List<java.util.Map<String, Object>> l = libraryEntries();
        if (i < 0 || i >= l.size()) return;
        l.remove(i);
        setLibrary(l);
    }

    /** Draws a library entry (previews): applies it, draws, puts the current look back. */
    public void drawEntryAt(java.util.Map<String, Object> m, float cx, float cy, float k) {
        java.util.Map<String, Object> keep = snapshot();
        boolean tc = targetColor.on();
        apply(m);
        targetColor.set(false);
        drawAt(cx, cy, k);
        apply(keep);
        targetColor.set(tc);
    }

    /** Draws at (cx, cy) in the current units, {@code k} pixels per unit (previews use k > 1). */
    public void drawAt(float cx, float cy, float k) {
        int base = onTarget() ? target.argb() : color.argb();
        int a = Math.round(opacity.getInt() * 2.55f);
        int c = (a << 24) | (base & 0xFFFFFF);
        int o = (a << 24);
        boolean inv = invert.on();
        java.util.List<float[]> parts = new java.util.ArrayList<float[]>();
        if (style.is("Pixel art")) {
            CrosshairArt img = art();
            float px = pixelSize.getInt() * k, half = img.size * px / 2f;
            float x0 = Math.round(cx - half), y0 = Math.round(cy - half);
            for (int y = 0; y < img.size; y++)
                for (int x = 0; x < img.size; x++)
                    if (img.get(x, y)) parts.add(new float[]{x0 + x * px, y0 + y * px, px, px});
        } else {
            float t = thickness.getInt() * k, l = length.getInt() * k, g = gap.getInt() * k;
            float ox = Math.round(cx - t / 2f), oy = Math.round(cy - t / 2f);
            if (style.is("Cross") || style.is("Cross + dot") || style.is("T")) {
                if (!style.is("T")) parts.add(new float[]{ox, oy - g - l, t, l});     // up
                parts.add(new float[]{ox, oy + t + g, t, l});                          // down
                parts.add(new float[]{ox - g - l, oy, l, t});                          // left
                parts.add(new float[]{ox + t + g, oy, l, t});                          // right
            }
            if (style.is("Cross + dot") || style.is("Dot")) {
                float d = style.is("Dot") ? Math.max(t, l / 2f) : t;
                parts.add(new float[]{Math.round(cx - d / 2f), Math.round(cy - d / 2f), d, d});
            }
            if (style.is("Square")) {
                float sz = g * 2 + t + l;
                float x = Math.round(cx - sz / 2f), y = Math.round(cy - sz / 2f);
                parts.add(new float[]{x, y, sz, t});
                parts.add(new float[]{x, y + sz - t, sz, t});
                parts.add(new float[]{x, y, t, sz});
                parts.add(new float[]{x + sz - t, y, t, sz});
            }
            if (style.is("X")) {
                int n = Math.round(l / k);
                for (int i = 0; i < n; i++) {
                    float d = (g / k + i + 1) * k;
                    for (int sx = -1; sx <= 1; sx += 2)
                        for (int sy = -1; sy <= 1; sy += 2)
                            parts.add(new float[]{Math.round(cx + sx * d - t / 2f), Math.round(cy + sy * d - t / 2f), t, t});
                }
            }
            if (style.is("Circle")) {
                float r = g + l / 2f + t;
                if (outline.on() && !inv) RenderUtil.arc(cx, cy, r, t + 2 * k, 0, 360, o);
                RenderUtil.arc(cx, cy, r, t, 0, 360, c);
            }
        }
        if (outline.on() && !inv) {
            java.util.List<float[]> out = new java.util.ArrayList<float[]>(parts.size());
            for (float[] p : parts) out.add(new float[]{p[0] - k, p[1] - k, p[2] + 2 * k, p[3] + 2 * k});
            quads(out, o, false);
        }
        quads(parts, c, inv);
    }

    /** All rectangles in one draw call (a 64x64 design is thousands of pixels). */
    private static void quads(java.util.List<float[]> rects, int c, boolean inv) {
        if (rects.isEmpty()) return;
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        if (inv) {
            GlStateManager.tryBlendFuncSeparate(775, 769, 1, 0);   // vanilla-style: shows the opposite of what's behind
            GlStateManager.color(1f, 1f, 1f, 1f);
        } else {
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
            GlStateManager.color((c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f, (c >>> 24) / 255f);
        }
        net.minecraft.client.renderer.Tessellator tess = net.minecraft.client.renderer.Tessellator.getInstance();
        net.minecraft.client.renderer.WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(org.lwjgl.opengl.GL11.GL_QUADS, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION);
        for (float[] r : rects) {
            wr.pos(r[0], r[1] + r[3], 0).endVertex();
            wr.pos(r[0] + r[2], r[1] + r[3], 0).endVertex();
            wr.pos(r[0] + r[2], r[1], 0).endVertex();
            wr.pos(r[0], r[1], 0).endVertex();
        }
        tess.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.color(1f, 1f, 1f, 1f);
    }
}

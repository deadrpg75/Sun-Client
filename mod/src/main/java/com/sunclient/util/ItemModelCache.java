package com.sunclient.util;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Item models (held swords, armour items, the enchantment glint pass) are drawn by building every quad on the CPU and
 * uploading it again each frame. Their geometry never changes, so after a model has been drawn a few times with the
 * same colour its vertices are kept in a GPU vertex buffer and drawn from there.
 *
 * Left alone: models with tinted quads drawn for a real stack (dyed leather, potions: the colour comes from the stack),
 * OptiFine shaders (extra vertex attributes) and emissive textures, and models that are new objects every frame
 * (they never reach the compile count). The cache is size-limited and freed on resource reloads.
 */
public final class ItemModelCache {
    private ItemModelCache() {}

    private static final int COMPILE_AFTER = 3, MAX = 768;

    private static final class Key {
        final IBakedModel model; final int colour;
        Key(IBakedModel model, int colour) { this.model = model; this.colour = colour; }
        @Override public boolean equals(Object o) { return o instanceof Key && ((Key) o).model == model && ((Key) o).colour == colour; }
        @Override public int hashCode() { return System.identityHashCode(model) * 31 + colour; }
    }

    private static final class Slot { int hits; int vbo; int count; int mode; net.minecraft.client.renderer.vertex.VertexFormat format; boolean tinted; boolean noCache; int maxTint; }

    private static final Map<Key, Slot> CACHE = new LinkedHashMap<Key, Slot>(256, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, Slot> e) {
            if (size() <= MAX) return false;
            if (e.getValue().vbo > 0) OpenGlHelper.glDeleteBuffers(e.getValue().vbo);
            return true;
        }
    };

    /** The slot being recorded by the current renderModel call. */
    private static Slot recording;
    private static boolean disabled;
    private static long optiCheck;
    private static boolean optiBlocks;

    public static int compiled, replayed, skipped;
    private static long logAt;
    private static void log() {
        if (!Boolean.getBoolean("sun.itemcache.log")) return;
        long now = System.currentTimeMillis();
        if (now - logAt < 2000) return;
        logAt = now;
        com.sunclient.SunClient.LOG.info("[itemcache] {} cached models, {} compiled, {} replayed, {} drawn as usual, opti block {}", CACHE.size(), compiled, replayed, skipped, optiBlocks);
    }

    public static boolean on() {
        if (disabled || !OpenGlHelper.useVbo()) return false;
        com.sunclient.module.mods.Performance p = com.sunclient.module.mods.Performance.INSTANCE;
        if (p != null && !p.itemCache.get()) return false;
        long now = System.currentTimeMillis();
        if (now - optiCheck > 1000) { optiCheck = now; optiBlocks = optiFineBlocks(); }
        return !optiBlocks;
    }

    /**
     * Start of RenderItem.renderModel(model, colour, stack): 1 = drawn from the cache (skip the original), 2 = the
     * original runs and its Tessellator.draw() is recorded (see capture), 0 = draw as usual.
     */
    public static int begin(IBakedModel model, int colour, ItemStack stack) {
        log();
        if (model == null || recording != null || !on()) { skipped++; return 0; }
        Slot e = CACHE.get(new Key(model, colour));
        if (e == null) {
            e = new Slot();
            e.maxTint = maxTint(model);
            e.tinted = e.maxTint >= 0;
            CACHE.put(new Key(model, colour), e);
        }
        if (e.noCache || (e.tinted && stack != null && !white(e, colour, stack))) { skipped++; return 0; }
        if (e.vbo > 0) { replayed++; draw(e); return 1; }
        if (++e.hits < COMPILE_AFTER) return 0;
        recording = e;
        return 2;
    }

    /** Tessellator.draw() inside renderModel: while recording, keeps the vertices in a buffer on the GPU and draws them from there. */
    public static boolean capture(net.minecraft.client.renderer.Tessellator t) {
        Slot e = recording;
        if (e == null) return false;
        recording = null;
        WorldRenderer wr = t.getWorldRenderer();
        wr.finishDrawing();
        VertexFormat f = wr.getVertexFormat();
        int n = wr.getVertexCount();
        if (n == 0 || !supported(f)) { e.noCache = true; drawAndReset(t, wr); return true; }
        java.nio.ByteBuffer data = wr.getByteBuffer().duplicate();
        data.position(0).limit(n * f.getNextOffset());
        int vbo = OpenGlHelper.glGenBuffers();
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, vbo);
        OpenGlHelper.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, data, OpenGlHelper.GL_STATIC_DRAW);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        e.vbo = vbo; e.count = n; e.mode = wr.getDrawMode(); e.format = f;
        wr.reset();
        compiled++;
        draw(e);
        return true;
    }

    /** renderModel returned: nothing was drawn through the Tessellator (empty model), forget the recording. */
    public static void end() { recording = null; }

    private static void drawAndReset(net.minecraft.client.renderer.Tessellator t, WorldRenderer wr) {
        new net.minecraft.client.renderer.WorldVertexBufferUploader().draw(wr);   // what Tessellator.draw() does after finishDrawing
    }

    private static boolean supported(VertexFormat f) {
        for (VertexFormatElement el : f.getElements()) {
            switch (el.getUsage()) {
                case POSITION: case COLOR: case NORMAL: case PADDING: break;
                case UV: if (el.getIndex() != 0) return false; break;
                default: return false;
            }
        }
        return true;
    }

    private static void draw(Slot e) {
        VertexFormat f = e.format;
        int stride = f.getNextOffset();
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, e.vbo);
        java.util.List<VertexFormatElement> els = f.getElements();
        boolean colour = false;
        for (int i = 0; i < els.size(); i++) {
            VertexFormatElement el = els.get(i);
            long off = f.getOffset(i);
            int type = el.getType().getGlConstant(), size = el.getElementCount();
            switch (el.getUsage()) {
                case POSITION: GL11.glVertexPointer(size, type, stride, off); GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY); break;
                case COLOR: GL11.glColorPointer(size, type, stride, off); GL11.glEnableClientState(GL11.GL_COLOR_ARRAY); colour = true; break;
                case NORMAL: GL11.glNormalPointer(type, stride, off); GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY); break;
                case UV:
                    OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
                    GL11.glTexCoordPointer(size, type, stride, off);
                    GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
                    break;
                default: break;
            }
        }
        GL11.glDrawArrays(e.mode, 0, e.count);
        for (VertexFormatElement el : els) {
            switch (el.getUsage()) {
                case POSITION: GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY); break;
                case COLOR: GL11.glDisableClientState(GL11.GL_COLOR_ARRAY); break;
                case NORMAL: GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY); break;
                case UV: OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit); GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY); break;
                default: break;
            }
        }
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        if (colour) GlStateManager.resetColor();             // what the vanilla uploader does after a colour array
    }

    /** Resource reload (new models, new atlas): drop everything. */
    public static void clear() {
        for (Slot e : CACHE.values()) if (e.vbo > 0) OpenGlHelper.glDeleteBuffers(e.vbo);
        CACHE.clear();
    }

    /** The highest tint index the model uses (-1 = none; generated item models tint layer N with index N). */
    private static int maxTint(IBakedModel model) {
        int max = -1;
        try {
            for (BakedQuad q : model.getGeneralQuads()) if (q.hasTintIndex()) max = Math.max(max, q.getTintIndex());
            for (EnumFacing f : EnumFacing.values()) for (BakedQuad q : model.getFaceQuads(f)) if (q.hasTintIndex()) max = Math.max(max, q.getTintIndex());
        } catch (RuntimeException ex) { return 99; }
        return max;
    }

    /** True when the stack tints every layer white (most items), so the quads look exactly like the untinted ones. */
    private static boolean white(Slot e, int colour, ItemStack stack) {
        if (colour != -1) return true;                    // an explicit colour wins over tints
        if (e.maxTint > 8) return false;
        try {
            for (int t = 0; t <= e.maxTint; t++) if ((stack.getItem().getColorFromItemStack(stack, t) & 0xFFFFFF) != 0xFFFFFF) return false;
        } catch (RuntimeException ex) { return false; }
        return true;
    }

    private static java.lang.reflect.Method shaders, emissive, multiTexture;
    private static boolean looked;
    static boolean optiFineBlocks() {
        try {
            if (!looked) {
                looked = true;
                try { shaders = Class.forName("Config").getMethod("isShaders"); } catch (Throwable ignored) {}
                try { emissive = Class.forName("net.optifine.EmissiveTextures").getMethod("isActive"); } catch (Throwable ignored) {}
                try { multiTexture = Class.forName("Config").getMethod("isMultiTexture"); } catch (Throwable ignored) {}
            }
            if (shaders != null && (Boolean) shaders.invoke(null)) return true;
            if (multiTexture != null && (Boolean) multiTexture.invoke(null)) return true;
            return emissive != null && (Boolean) emissive.invoke(null);
        } catch (Throwable t) { return false; }
    }
}

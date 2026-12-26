package com.sunclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Name tags of the world's entities (players, the health line under them, holograms) drawn together. Each tag used
 * to be a background draw plus its text twice (once through walls, once with depth), each with its own state
 * changes. Inside the entity loop a tag's billboard matrix is taken from GL, its background corners and the font's
 * character quads are put in eye space with the entity's light, and at the end of the loop all backgrounds, then
 * all see-through text, then all normal text are drawn: three draws for every tag in view.
 * Tags with underlined or struck-through text, or when text batching is off, draw the usual way.
 */
public final class NameTagBatch {
    private NameTagBatch() {}

    private static final int F = 11;                          // x y z u v lu lv r g b a
    private static boolean open, allowed, capturing;
    private static long checkAt;
    private static final FloatBuffer MV = BufferUtils.createFloatBuffer(16);
    private static final float[] m = new float[16];
    private static float capLX, capLY;

    private static final class Buf {
        FloatBuffer b = BufferUtils.createFloatBuffer(F * 256);
        int verts;
        void ensure(int more) {
            if ((verts + more) * F <= b.capacity()) return;
            FloatBuffer bigger = BufferUtils.createFloatBuffer(Math.max(b.capacity() * 2, (verts + more) * F));
            b.position(0).limit(verts * F);
            bigger.put(b);
            b = bigger;
        }
    }
    private static final Buf BACK = new Buf();
    private static final Map<ResourceLocation, Buf> TEXT = new LinkedHashMap<ResourceLocation, Buf>();
    private static final ResourceLocation ASCII = new ResourceLocation("textures/font/ascii.png");

    static void open() {
        long now = System.currentTimeMillis();
        if (now - checkAt > 500) {
            checkAt = now;
            com.sunclient.module.mods.Performance p = com.sunclient.module.mods.Performance.INSTANCE;
            allowed = p != null && p.isEnabled() && p.groupNameTags.get() && !ItemModelCache.optiFineBlocks()
                    && !Boolean.getBoolean("sun.nogroup");
        }
        open = allowed && FontBatch.enabled();
    }

    /**
     * Render.renderLivingLabel: true = the tag was queued (or is out of range), skip the original.
     * Same distance check, transform and layout as the original.
     */
    public static boolean queue(Entity entity, Entity viewer, FontRenderer font, String text, double x, double y, double z,
                                int maxDistance, float viewY, float viewX) {
        if (!open || text == null || viewer == null || font == null) return false;
        if (text.indexOf('\u00a7') >= 0) {
            String low = text.toLowerCase();
            if (low.contains("\u00a7n") || low.contains("\u00a7m")) return false;
        }
        if (entity.getDistanceSqToEntity(viewer) > (double) maxDistance * maxDistance) return true;
        float scale = 0.016666668F * 1.6F;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) y + entity.height + 0.5F, (float) z);
        GlStateManager.rotate(-viewY, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(viewX, 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(-scale, -scale, scale);
        MV.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MV);
        MV.get(m);
        capLX = ModelBatch.lightX();
        capLY = ModelBatch.lightY();
        int k = text.equals("deadmau5") ? -10 : 0;
        int half = font.getStringWidth(text) / 2;
        BACK.ensure(4);
        put(BACK, -half - 1, -1 + k, 0, 0);
        put(BACK, -half - 1, 8 + k, 0, 0);
        put(BACK, half + 1, 8 + k, 0, 0);
        put(BACK, half + 1, -1 + k, 0, 0);
        capturing = true;
        try {
            font.drawString(text, -font.getStringWidth(text) / 2, k, 553648127);
        } finally {
            capturing = false;
            GlStateManager.popMatrix();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
        return true;
    }

    private static void put(Buf o, float lx, float ly, float u, float v) {
        FloatBuffer b = o.b;
        b.limit(b.capacity());
        b.position(o.verts * F);
        b.put(m[0] * lx + m[4] * ly + m[12]).put(m[1] * lx + m[5] * ly + m[13]).put(m[2] * lx + m[6] * ly + m[14]);
        b.put(u).put(v).put(capLX).put(capLY);
        b.put(0f).put(0f).put(0f).put(0.25f);
        o.verts++;
    }

    /** FontBatch.flush while a tag's text is collected: the quads go to the tag queue. */
    static boolean font(FloatBuffer src, int count, ResourceLocation texture) {
        if (!capturing) return false;
        ResourceLocation key = texture == null ? ASCII : texture;
        Buf o = TEXT.get(key);
        if (o == null) { o = new Buf(); TEXT.put(key, o); }
        o.ensure(count);
        FloatBuffer b = o.b;
        b.limit(b.capacity());
        b.position(o.verts * F);
        for (int i = 0; i < count; i++) {
            int s = i * 9;                                      // FontBatch: x y z u v r g b a (local)
            float lx = src.get(s), ly = src.get(s + 1), lz = src.get(s + 2);
            b.put(m[0] * lx + m[4] * ly + m[8] * lz + m[12]).put(m[1] * lx + m[5] * ly + m[9] * lz + m[13]).put(m[2] * lx + m[6] * ly + m[10] * lz + m[14]);
            b.put(src.get(s + 3)).put(src.get(s + 4)).put(capLX).put(capLY);
            b.put(src.get(s + 5)).put(src.get(s + 6)).put(src.get(s + 7)).put(src.get(s + 8));
        }
        o.verts += count;
        return true;
    }

    /** End of the entity loop: backgrounds, see-through text, normal text. */
    static void close() {
        open = false;
        if (BACK.verts == 0) { for (Buf b : TEXT.values()) b.verts = 0; return; }
        if (OpenGlHelper.useVbo()) OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableAlpha();
        try {
            GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
            GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);

            GlStateManager.disableTexture2D();
            draw(BACK, false);
            GlStateManager.enableTexture2D();
            GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            Minecraft mc = Minecraft.getMinecraft();
            for (Map.Entry<ResourceLocation, Buf> e : TEXT.entrySet()) {
                if (e.getValue().verts == 0) continue;
                mc.getTextureManager().bindTexture(e.getKey());
                draw(e.getValue(), true);
            }
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            for (Map.Entry<ResourceLocation, Buf> e : TEXT.entrySet()) {
                Buf o = e.getValue();
                if (o.verts == 0) continue;
                for (int i = 0; i < o.verts; i++) o.b.put(i * F + 10, 1.0f);   // the normal pass is opaque text
                mc.getTextureManager().bindTexture(e.getKey());
                draw(o, true);
            }
        } finally {
            BACK.verts = 0;
            for (Buf b : TEXT.values()) b.verts = 0;
            if (TEXT.size() > 32) TEXT.clear();
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
            GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
            GlStateManager.resetColor();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.enableTexture2D();
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            GlStateManager.enableLighting();
            GlStateManager.disableBlend();
            GL11.glPopMatrix();
        }
    }

    private static void draw(Buf o, boolean textured) {
        FloatBuffer b = o.b;
        int n = o.verts;
        b.limit(n * F);
        b.position(0); GL11.glVertexPointer(3, F * 4, b.slice());
        if (textured) { b.position(3); GL11.glTexCoordPointer(2, F * 4, b.slice()); }
        b.position(7); GL11.glColorPointer(4, F * 4, b.slice());
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
        b.position(5); GL11.glTexCoordPointer(2, F * 4, b.slice());
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        if (!QuadIndex.draw(GL11.GL_QUADS, 0, n)) GL11.glDrawArrays(GL11.GL_QUADS, 0, n);
        b.limit(b.capacity());
    }
}

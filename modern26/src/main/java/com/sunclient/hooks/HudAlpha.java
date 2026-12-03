package com.sunclient.hooks;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** The Opacity of the HUD element being drawn: every shape, text and item submitted meanwhile is made that see-through. */
public final class HudAlpha {
    private HudAlpha() {}

    public static float value = 1f;
    /** Items are drawn later, so their opacity is remembered. */
    public static final Map<Object, Float> ITEMS = Collections.synchronizedMap(new WeakHashMap<>());

    public static int color(int argb) {
        if (value >= 0.995f) return argb;
        int a = argb >>> 24;
        return (Math.max(a == 0 ? 0 : 1, Math.round(a * value)) << 24) | (argb & 0xFFFFFF);
    }

    public static GuiElementRenderState wrap(GuiElementRenderState e) { return value >= 0.995f ? e : new Faded(e, value); }

    private record Faded(GuiElementRenderState e, float a) implements GuiElementRenderState {
        @Override public void buildVertices(VertexConsumer v) { e.buildVertices(new Consumer(v, a)); }
        @Override public com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline() { return e.pipeline(); }
        @Override public TextureSetup textureSetup() { return e.textureSetup(); }
        @Override public ScreenRectangle scissorArea() { return e.scissorArea(); }
        @Override public ScreenRectangle bounds() { return e.bounds(); }
    }

    private record Consumer(VertexConsumer v, float a) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { v.addVertex(x, y, z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int al) { v.setColor(r, g, b, Math.round(al * a)); return this; }
        @Override public VertexConsumer setColor(int c) { v.setColor((Math.round((c >>> 24) * a) << 24) | (c & 0xFFFFFF)); return this; }
        @Override public VertexConsumer setUv(float x, float y) { v.setUv(x, y); return this; }
        @Override public VertexConsumer setUv1(int x, int y) { v.setUv1(x, y); return this; }
        @Override public VertexConsumer setUv2(int x, int y) { v.setUv2(x, y); return this; }
        @Override public VertexConsumer setUv3(float x, float y) { v.setUv3(x, y); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { v.setNormal(x, y, z); return this; }
        @Override public VertexConsumer setLineWidth(float w) { v.setLineWidth(w); return this; }
    }
}

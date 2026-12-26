package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * Liquid glass. The blur and the lens edge behind the Solar Mods panel are a post effect over the world
 * (post_effect/liquid_glass_N, N = pixels per point); this adds the tint, the bright rim and the highlights.
 */
public final class Glass {
    private Glass() {}

    /** post_effect/liquid_glass_{density}_{size}_{blur}: density 1 or 2 pixels per point, Look size, Look blur. */
    private static final ResourceLocation[] IDS = new ResourceLocation[12];

    public static boolean on() { return ClientSettings.get().liquidGlass; }

    static void capture() {}

    /** How solid the next pane is (1 = fully there), for things that fade. */
    static float fade = 1;

    /** The post effect to run after the world this frame, or null. */
    public static ResourceLocation effect() {
        Minecraft mc = Minecraft.getInstance();
        if (!on() || mc.level == null || !(mc.screen instanceof SunScreen) || !((SunScreen) mc.screen).inMenu()) return null;
        int d = mc.getWindow().getWidth() > mc.getWindow().getScreenWidth() * 1.4f ? 2 : 1, sz = Look.sizeIndex(), bl = Look.blur() > 10 ? 1 : 0;
        int i = (d - 1) * 6 + sz * 2 + bl;
        if (IDS[i] == null) IDS[i] = ResourceLocation.fromNamespaceAndPath("sunclient", "liquid_glass_" + d + "_" + sz + "_" + bl);
        return IDS[i];
    }

    static boolean draw(float x, float y, float w, float h, float r, int tint) {
        if (!on()) return false;
        float a = (tint >>> 24) / 255f;
        RenderUtil.roundedRect(x, y, w, h, r, fade >= 1 ? tint : Theme.alpha(tint, Math.round(a * 255 * fade)));
        // light falls from the top left: a bright rim there and at the bottom right, dim on the other two sides
        RenderUtil.glassRim(x, y, w, h, r, 0.9f, (0.35f + 0.5f * a) * fade);
        return true;
    }
}

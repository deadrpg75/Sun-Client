package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Liquid glass. The blur and the lens edge behind the Solar Mods panel are a post effect over the world
 * (post_effect/liquid_glass_N, N = pixels per point); this adds the tint, the bright rim and the highlights.
 */
public final class Glass {
    private Glass() {}

    private static final Identifier[] IDS = {Identifier.fromNamespaceAndPath("sunclient", "liquid_glass_1"), Identifier.fromNamespaceAndPath("sunclient", "liquid_glass_2")};

    public static boolean on() { return ClientSettings.get().liquidGlass; }

    static void capture() {}

    /** The post effect to run after the world this frame, or null. */
    public static Identifier effect() {
        Minecraft mc = Minecraft.getInstance();
        if (!on() || mc.level == null || !(mc.gui.screen() instanceof VortexScreen) || !((VortexScreen) mc.gui.screen()).inMenu()) return null;
        return IDS[mc.getWindow().getWidth() > mc.getWindow().getScreenWidth() * 1.4f ? 1 : 0];
    }

    static boolean draw(float x, float y, float w, float h, float r, int tint) {
        if (!on()) return false;
        RenderUtil.roundedRect(x, y, w, h, r, tint);
        float a = (tint >>> 24) / 255f;
        // light falls from the top left: a bright rim there and at the bottom right, dim on the other two sides
        RenderUtil.glassRim(x, y, w, h, r, 0.9f, 0.35f + 0.5f * a);
        return true;
    }
}

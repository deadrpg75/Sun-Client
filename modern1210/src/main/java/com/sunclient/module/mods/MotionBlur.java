package com.sunclient.module.mods;

import com.sunclient.module.Module;
import com.sunclient.module.Setting;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;

/** Motion Blur: blends each frame with the ones before it (a post effect with a persistent "previous" target). */
public final class MotionBlur extends Module {
    public final Setting.Num strength = add(new Setting.Num("Strength", 3, 1, 5, 1));
    private static final ResourceLocation[] IDS = new ResourceLocation[5];
    static { for (int i = 0; i < 5; i++) IDS[i] = ResourceLocation.fromNamespaceAndPath("sunclient", "motion_blur_" + (i + 1)); }

    public MotionBlur() { super("motion_blur", "Motion Blur", "Smooth trails when turning", Category.VISUAL, false); }

    /** Called right after the world is drawn, before the HUD. */
    public void apply(GraphicsResourceAllocator pool) {
        if (!on()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        int i = (int) Math.max(1, Math.min(5, Math.round(strength.get()))) - 1;
        try {
            PostChain chain = mc.getShaderManager().getPostChain(IDS[i], LevelTargetBundle.MAIN_TARGETS);
            if (chain != null) chain.process(mc.getMainRenderTarget(), pool);
        } catch (Exception ignored) {}
    }
}

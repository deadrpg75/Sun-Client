package com.sunclient.module.mods;

import com.sunclient.module.Module;
import com.sunclient.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Motion Blur: blends each frame with the ones before it (a post effect with a persistent "previous" target).
 * 26.x: added to the game's own list of post effects each frame (GameRendererPostMixin), so it runs after the world.
 */
public final class MotionBlur extends Module {
    public final Setting.Num strength = add(new Setting.Num("Strength", 3, 1, 5, 1));
    private static final Identifier[] IDS = new Identifier[5];
    static { for (int i = 0; i < 5; i++) IDS[i] = Identifier.fromNamespaceAndPath("sunclient", "motion_blur_" + (i + 1)); }

    public MotionBlur() { super("motion_blur", "Motion Blur", "Smooth trails when you turn (costs a little FPS).", Category.VISUAL, false); }

    /** Adds this frame's motion blur to the requested post effects (first, before the game's own). */
    public void request(List<Identifier> effects) {
        if (!on()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        int i = (int) Math.max(1, Math.min(5, Math.round(strength.get()))) - 1;
        effects.add(0, IDS[i]);
    }
}

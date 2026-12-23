package com.sunclient.rewind;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

/** Starts a stand-in's arm swing (the API differs between versions). */
final class RewindSwing {
    private RewindSwing() {}
    static void swing(LivingEntity l) { l.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false); }

    static float attack(LivingEntity l) { return l.getSwingAnimation(1f); }
    static boolean hudHidden() { return net.minecraft.client.Minecraft.getInstance().gui.hud.isHidden(); }
    static void hideHud(boolean h) { if (hudHidden() != h) net.minecraft.client.Minecraft.getInstance().gui.hud.toggle(); }
}

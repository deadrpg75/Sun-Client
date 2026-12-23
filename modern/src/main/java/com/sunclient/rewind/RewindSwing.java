package com.sunclient.rewind;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

/** Starts a stand-in's arm swing (the API differs between versions). */
final class RewindSwing {
    private RewindSwing() {}
    static void swing(LivingEntity l) { l.swing(InteractionHand.MAIN_HAND); }

    static float attack(LivingEntity l) { return l.getAttackAnim(1f); }
    static boolean hudHidden() { return net.minecraft.client.Minecraft.getInstance().options.hideGui; }
    static void hideHud(boolean h) { net.minecraft.client.Minecraft.getInstance().options.hideGui = h; }
}

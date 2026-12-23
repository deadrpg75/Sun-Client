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

    /** Let the world renderer pick visible sections again (after the replay camera was far away). */
    static void refreshChunks() { net.minecraft.client.Minecraft.getInstance().levelRenderer.needsUpdate(); }
    static void grab(com.mojang.blaze3d.platform.Window w, boolean on, double x, double y) {
        com.mojang.blaze3d.platform.InputConstants.grabOrReleaseMouse(w, on ? 212995 : 212993, x, y);
    }
}

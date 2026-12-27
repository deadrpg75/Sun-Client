package com.sunclient.emote;

import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;

/**
 * Which emote you are playing, and its camera. From first person the camera glides out to third person, the emote
 * plays, and it glides back in (both quick); in a third-person view the camera mode is left alone. While an emote
 * plays your facing is locked and the mouse orbits the camera around you, so you can watch from any side. Moving,
 * jumping or attacking ends the emote (and the orbit), so it never works as a free-look while you play.
 */
public final class Emotes {
    private Emotes() {}

    private static final float IN_MS = 260, OUT_MS = 220, NEAR = 0.35f, FAR = 4f;
    private static Emote current;
    private static long startedAt, endingAt, camStart;
    private static boolean fromFirstPerson, ending;
    private static float baseYaw, basePitch, userYaw, userPitch, endYaw, endPitch;

    public static Emote current() { return current; }

    /** True while the camera belongs to the emote (orbit, locked facing). */
    public static boolean active() { return current != null; }

    public static void play(Emote e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (current == null) {
            fromFirstPerson = mc.options.getCameraType().isFirstPerson();
            baseYaw = mc.player.getYRot();
            basePitch = mc.player.getXRot();
            userYaw = 0;
            userPitch = 0;
            camStart = System.currentTimeMillis();
            if (fromFirstPerson) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        current = e;
        ending = false;
        startedAt = System.currentTimeMillis();
        EmoteSync.send(e);
    }

    /** Ends the emote: glides back to first person if it started there. */
    public static void stop() {
        if (current == null || ending) return;
        if (System.currentTimeMillis() - startedAt < current.length * 1000 - 100) EmoteSync.send(null);   // cut short
        endYaw = camYaw();
        endPitch = camPitch();
        ending = true;
        endingAt = System.currentTimeMillis();
        if (!fromFirstPerson) finish();
    }

    private static void finish() {
        Minecraft mc = Minecraft.getInstance();
        if (fromFirstPerson && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(CameraType.FIRST_PERSON);
        current = null;
        ending = false;
    }

    /** Client tick: ends the emote when it is over, or when you move, jump or attack. */
    public static void tick() {
        if (current == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) { finish(); return; }
        if (ending) { if (System.currentTimeMillis() - endingAt >= OUT_MS) finish(); return; }
        float t = (System.currentTimeMillis() - startedAt) / 1000f;
        Input in = mc.player.input.keyPresses;
        boolean moved = in.forward() || in.backward() || in.left() || in.right() || in.jump() || in.shift();
        if (t > current.length || moved || mc.player.getSwingAnimation(1f) > 0 || mc.options.keyUse.isDown()) stop();
    }

    /** Render frames too, so the glide back ends exactly on time even between ticks. */
    public static void frame() {
        if (current != null && ending && System.currentTimeMillis() - endingAt >= OUT_MS) finish();
    }

    /** Mouse movement while emoting turns the camera, not you. */
    public static void orbit(double dx, double dy) {
        if (ending) return;
        userYaw += (float) dx * 0.15f;
        userPitch = Math.max(-70f, Math.min(70f, userPitch + (float) dy * 0.15f));
    }

    private static float ease(float k) { k = Math.max(0, Math.min(1, k)); return 1 - (1 - k) * (1 - k) * (1 - k); }

    /**
     * Camera yaw: from first person it sweeps round to your front while gliding out (so you see the emote), and
     * back behind you while gliding in at the end. Your mouse orbits on top of that.
     */
    public static float camYaw() {
        if (!fromFirstPerson) return baseYaw + userYaw;
        long now = System.currentTimeMillis();
        if (ending) return lerpAngle(endYaw, baseYaw, ease((now - endingAt) / OUT_MS));
        return baseYaw + 180 * ease((now - camStart) / (IN_MS * 1.5f)) + userYaw;
    }

    public static float camPitch() {
        float p;
        if (!fromFirstPerson) p = basePitch + userPitch;
        else if (ending) p = endPitch + (basePitch - endPitch) * ease((System.currentTimeMillis() - endingAt) / OUT_MS);
        else p = basePitch + (12 - basePitch) * ease((System.currentTimeMillis() - camStart) / IN_MS) + userPitch;
        return Math.max(-80f, Math.min(85f, p));
    }

    private static float wrap(float a) { a %= 360; if (a >= 180) a -= 360; if (a < -180) a += 360; return a; }

    /** From angle a toward b the short way round, at k (0..1). */
    private static float lerpAngle(float a, float b, float k) { return a + wrap(b - a) * k; }

    /** Camera distance now (blocks): the glide out and back in when the emote started in first person. */
    public static float distance() {
        if (!fromFirstPerson) return FAR;
        long now = System.currentTimeMillis();
        float k;
        if (ending) k = 1 - Math.min(1, (now - endingAt) / OUT_MS);
        else k = Math.min(1, (now - camStart) / IN_MS);
        k = 1 - (1 - k) * (1 - k) * (1 - k);
        return NEAR + (FAR - NEAR) * k;
    }

    /** From the model mixin: poses the player with this entity id while they emote (yours blends out while ending). */
    public static void pose(HumanoidModel<?> model, int id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (id != mc.player.getId()) {                                // another Sun Client player's emote
            float[] time = new float[1];
            Emote other = EmoteSync.emoteOf(id, time);
            if (other != null) other.apply(model, Math.min(time[0], other.length), false);
            return;
        }
        if (current == null) return;
        float t = (System.currentTimeMillis() - startedAt) / 1000f;
        if (ending) t = Math.max(t, current.length - Math.max(0, 0.25f - (System.currentTimeMillis() - endingAt) / 1000f));
        current.apply(model, Math.min(t, current.length), false);
    }

    /** True for your own player (the one the emote camera follows). */
    public static boolean isYou(Entity e) { return e != null && e == Minecraft.getInstance().player; }

    /** True while the camera should orbit you instead of looking where you look. */
    public static boolean camera() { return current != null && isYou(Minecraft.getInstance().getCameraEntity()); }

    /** The emote key opens the wheel even when another mod has a binding on the same key. */
    public static boolean takes(InputConstants.Key key) {
        Minecraft mc = Minecraft.getInstance();
        return com.sunclient.SunClient.EMOTES != null && !key.equals(InputConstants.UNKNOWN) && mc != null && mc.player != null && mc.gui.screen() == null
                && ((com.sunclient.mixin.KeyMappingAccess) com.sunclient.SunClient.EMOTES).sun$key().equals(key);
    }
}

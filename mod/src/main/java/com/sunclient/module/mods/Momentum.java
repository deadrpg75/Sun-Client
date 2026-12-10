package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;

/**
 * Camera feel, looks only: the view leans into strafes, widens a little with your speed and eases back smoothly.
 * Hook: MixinMomentum (roll before the camera is placed, FOV after Minecraft's).
 */
public class Momentum extends Module {
    public static Momentum INSTANCE;
    public final NumberSetting tilt = add(new NumberSetting("Strafe lean", 100, 0, 300, 10, "%"));
    public final NumberSetting fov = add(new NumberSetting("Speed FOV", 100, 0, 300, 10, "%"));
    public final NumberSetting smooth = add(new NumberSetting("Smoothness", 50, 0, 95, 5, "%"));
    public final BoolSetting onlySprint = add(new BoolSetting("Only while sprinting", false));

    private float roll, fovAdd;
    private long last;

    public Momentum() {
        super("Momentum", "The camera leans into strafes and widens with speed, smoothly", Category.MODS, false);
        withId("momentum");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled(); }

    /** Updated once per frame from the camera hook. */
    public void update(float pt) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0.016f : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float wantRoll = 0, wantFov = 0;
        if (mc.thePlayer != null && (!onlySprint.get() || mc.thePlayer.isSprinting())) {
            double yaw = Math.toRadians(mc.thePlayer.rotationYaw);
            double mx = mc.thePlayer.posX - mc.thePlayer.prevPosX, mz = mc.thePlayer.posZ - mc.thePlayer.prevPosZ;
            double side = mx * Math.cos(yaw) + mz * Math.sin(yaw);        // + = moving right
            wantRoll = (float) Math.max(-4, Math.min(4, side * 14)) * tilt.getFloat() / 100f;
            double speed = Math.sqrt(mx * mx + mz * mz);
            wantFov = (float) Math.min(8, speed * 18) * fov.getFloat() / 100f;
        }
        float k = 1 - (float) Math.pow(smooth.getFloat() / 100f, dt * 20);
        roll += (wantRoll - roll) * k;
        fovAdd += (wantFov - fovAdd) * k;
    }

    public float roll() { return roll; }

    public float fovAdd() { return fovAdd; }
}

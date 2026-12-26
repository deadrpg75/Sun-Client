package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.potion.Potion;

/**
 * Field of view on its own slider, never wider than 110°. Speed, slowness and sprinting each get their own FOV
 * (0 = the game's own change, scaled by "Sprint / speed FOV change"). Applied in ClientEvents.onFov.
 */
public class FovChanger extends Module {
    public static final float MAX = 110;
    public final NumberSetting fov = add(new NumberSetting("Field of view", 90, 30, MAX, 1, "°"));
    public final NumberSetting dynamic = add(new NumberSetting("Sprint / speed FOV change", 100, 0, 100, 5, "%").zeroLabel("Off"));
    public final NumberSetting underwater = add(new NumberSetting("Underwater FOV change", 100, 0, 100, 5, "%").zeroLabel("Off"));
    public final NumberSetting sprint = add(new NumberSetting("FOV while sprinting", 0, 0, MAX, 1, "°").zeroLabel("Game"));
    public final NumberSetting speed1 = add(new NumberSetting("FOV with Speed I", 0, 0, MAX, 1, "°").zeroLabel("Game"));
    public final NumberSetting speed2 = add(new NumberSetting("FOV with Speed II+", 0, 0, MAX, 1, "°").zeroLabel("Game"));
    public final NumberSetting slow = add(new NumberSetting("FOV with Slowness", 0, 0, MAX, 1, "°").zeroLabel("Game"));
    public final NumberSetting flying = add(new NumberSetting("FOV while flying", 0, 0, MAX, 1, "°").zeroLabel("Game"));

    public FovChanger() { super("FOV Changer", "Field of view slider", Category.MODS, false); withId("fov_changer"); }

    /** Replaces the base FOV from the Video settings with this module's value. */
    public float apply(float fovFromGame) {
        if (!isEnabled() || mc.gameSettings == null) return fovFromGame;
        float extra = fovFromGame - mc.gameSettings.fovSetting;          // sprint, speed, bow, water
        net.minecraft.entity.player.EntityPlayer p = mc.thePlayer;
        boolean water = p != null && p.isInsideOfMaterial(net.minecraft.block.material.Material.water);
        float own = 0;
        if (p != null && !water && !p.isUsingItem()) {                     // the bow's zoom stays the game's
            if (p.isPotionActive(Potion.moveSlowdown)) own = slow.getFloat();
            else if (p.isPotionActive(Potion.moveSpeed)) own = (p.getActivePotionEffect(Potion.moveSpeed).getAmplifier() >= 1 ? speed2 : speed1).getFloat();
            if (own <= 0 && p.capabilities.isFlying) own = flying.getFloat();
            if (own <= 0 && p.isSprinting()) own = sprint.getFloat();
        }
        float out = own > 0 ? own : fov.getFloat() + extra * (water ? underwater : dynamic).getFloat() / 100f;
        return Math.max(1, Math.min(MAX, out));
    }
}

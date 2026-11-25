package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ColorSetting;
import com.vortexclient.module.setting.ModeSetting;
import com.vortexclient.module.setting.NumberSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Crosshair look while a target is under it. Uses vanilla's own crosshair target (mc.objectMouseOver), which
 * only picks an entity inside hitting range, so it shows exactly what the game already knows: a hit will land.
 * Works with the Crosshair mod (its look changes; with Crosshair off there is nothing to restyle).
 */
public class FocalPoint extends Module {
    public static FocalPoint INSTANCE;

    public final ModeSetting targets = add(new ModeSetting("Targets", "Players", "Players + mobs", "Anything you can hit"));
    public final BoolSetting changeColor = add(new BoolSetting("Change colour", true));
    public final ColorSetting color = add(new ColorSetting("Colour", 0xFFFF453A));
    public final NumberSetting opacity = add(new NumberSetting("Opacity", 100, 10, 100, 5, "%"));
    public final NumberSetting size = add(new NumberSetting("Size", 100, 50, 250, 10, "%"));
    public final ModeSetting shape;

    public FocalPoint() {
        super("Focal Point", "Crosshair changes colour, size or shape when a target is in hitting range", Category.MODS, false);
        withId("target_crosshair");
        String[] shapes = new String[Crosshair.STYLES.length + 1];
        shapes[0] = "Same";
        System.arraycopy(Crosshair.STYLES, 0, shapes, 1, Crosshair.STYLES.length);
        shape = add(new ModeSetting("Shape", shapes));
        INSTANCE = this;
    }

    /** A target under the crosshair, in range (vanilla only reports entities within reach). */
    public boolean active() {
        if (!isEnabled() || mc.objectMouseOver == null || mc.objectMouseOver.entityHit == null) return false;
        Entity e = mc.objectMouseOver.entityHit;
        if (e instanceof EntityPlayer) return !((EntityPlayer) e).isInvisible() || targets.is("Anything you can hit");
        if (targets.is("Players")) return false;
        return targets.is("Anything you can hit") || e instanceof EntityLivingBase;
    }
}

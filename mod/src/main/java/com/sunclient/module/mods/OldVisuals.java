package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;

/**
 * 1.7 animations, looks only: swing while blocking (block hitting), swing while eating / drinking / drawing a bow,
 * the smooth 1.7 sneak camera and red armour when hit. Nothing here changes what the server sees.
 * Hooks: MixinOldVisuals (first person transforms) and onTick (client-side swing).
 */
public class OldVisuals extends Module {
    public static OldVisuals INSTANCE;
    public final BoolSetting blockHit = add(new BoolSetting("Block hitting", true));
    public final BoolSetting useSwing = add(new BoolSetting("Swing while eating and using bows", true));
    public final BoolSetting oldSneak = add(new BoolSetting("Smooth sneak camera", true));
    public final BoolSetting armourRed = add(new BoolSetting("Armour turns red when hit", true));

    /** The smoothed eye height for the sneak camera. */
    public float eye = -1;

    public OldVisuals() {
        super("1.7 Visuals", "1.7 animations: block hitting, swing while using items, smooth sneak, red armour when hit", Category.MODS, false);
        withId("old_visuals");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled(); }

    /** Client-side swing while you hold attack and use an item (the server gets nothing). */
    @Override
    public void onTick() {
        if (mc.thePlayer == null || mc.currentScreen != null) return;
        ItemStack held = mc.thePlayer.getHeldItem();
        if (!mc.thePlayer.isUsingItem() || held == null || !mc.gameSettings.keyBindAttack.isKeyDown()) return;
        EnumAction a = held.getItemUseAction();
        boolean ok = a == EnumAction.BLOCK ? blockHit.get() : useSwing.get();
        if (!ok) return;
        if (!mc.thePlayer.isSwingInProgress || mc.thePlayer.swingProgressInt >= 3 || mc.thePlayer.swingProgressInt < 0) {
            mc.thePlayer.swingProgressInt = -1;
            mc.thePlayer.isSwingInProgress = true;
        }
    }
}

package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.NumberSetting;

/**
 * Item physics: dropped items stop floating and spinning. On the ground flat items (swords, pearls...) lie flat
 * facing up in a random direction and stacks pile up; blocks sit on the ground; while falling they tumble.
 * Hook: MixinItemPhysics replaces RenderEntityItem's per-item transform (vanilla: bob + spin).
 */
public class ItemPhysics extends Module {
    public static ItemPhysics INSTANCE;

    public final BoolSetting tumble = add(new BoolSetting("Tumble while falling", true));
    public final NumberSetting tumbleSpeed = add(new NumberSetting("Tumble speed", 100, 25, 300, 25, "%"));
    public final BoolSetting randomTurn = add(new BoolSetting("Random direction on the ground", true));

    public ItemPhysics() {
        super("Gravity", "Item physics: dropped items fall, tumble and lie flat instead of floating", Category.MODS, false);
        withId("item_physics");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled(); }
}

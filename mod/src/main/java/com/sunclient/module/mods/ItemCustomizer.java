package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;

/** Where and how big the item in your hand sits, and how fast it swings (looks only). Hook: MixinItemCustomizer. */
public class ItemCustomizer extends Module {
    public static ItemCustomizer INSTANCE;
    public final NumberSetting scale = add(new NumberSetting("Size", 100, 30, 200, 5, "%"));
    public final NumberSetting x = add(new NumberSetting("Left / right", 0, -100, 100, 5, ""));
    public final NumberSetting y = add(new NumberSetting("Up / down", 0, -100, 100, 5, ""));
    public final NumberSetting z = add(new NumberSetting("Forward / back", 0, -100, 100, 5, ""));
    public final NumberSetting rotX = add(new NumberSetting("Tilt", 0, -180, 180, 5, "°"));
    public final NumberSetting rotY = add(new NumberSetting("Turn", 0, -180, 180, 5, "°"));
    public final NumberSetting rotZ = add(new NumberSetting("Roll", 0, -180, 180, 5, "°"));
    public final NumberSetting swing = add(new NumberSetting("Swing speed", 100, 25, 300, 5, "%"));
    public final BoolSetting noEquip = add(new BoolSetting("No switch animation", false));
    public final BoolSetting hideEmptyHand = add(new BoolSetting("Hide empty hand", false));

    public ItemCustomizer() {
        super("Item Customizer", "Move, resize and turn the item in your hand, change the swing speed", Category.MODS, false);
        withId("item_customizer");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled(); }
}

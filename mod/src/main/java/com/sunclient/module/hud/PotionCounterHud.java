package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.ModeSetting;
import net.minecraft.init.Items;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import java.util.Collections;
import java.util.List;

/** Splash healing potions you carry (Pot PvP). */
public class PotionCounterHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("[count] pots");
    public final ModeSetting count = add(new ModeSetting("Count", "Healing", "All splash", "All potions"));

    public PotionCounterHud() { super("Potion Counter", "Healing potions you have left", false, 0.995f, 0.36f); }

    @Override
    protected List<String> lines(boolean editing) {
        if (mc.thePlayer == null) return Collections.singletonList("14 pots");
        int n = 0;
        for (ItemStack st : mc.thePlayer.inventory.mainInventory) {
            if (st == null || st.getItem() != Items.potionitem) continue;
            boolean splash = ItemPotion.isSplash(st.getMetadata());
            if (count.is("All potions")) { n += st.stackSize; continue; }
            if (!splash) continue;
            if (count.is("All splash")) { n += st.stackSize; continue; }
            List<PotionEffect> fx = Items.potionitem.getEffects(st);
            if (fx == null) continue;
            for (PotionEffect e : fx) if (e.getPotionID() == Potion.heal.id) { n += st.stackSize; break; }
        }
        return Collections.singletonList(shaped(n + (n == 1 ? " pot" : " pots"), "count", String.valueOf(n)));
    }
}

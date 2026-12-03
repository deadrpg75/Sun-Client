package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.TextSetting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** How many of each chosen item you carry (gapples, pearls, arrows…). */
public class ItemCounterHud extends TextHud {
    public final TextSetting items = add(new TextSetting("Items", "golden_apple,ender_pearl,arrow"));
    public final BoolSetting hideZero = add(new BoolSetting("Hide when none", false));
    private String cachedFor;
    private final List<Item> list = new ArrayList<Item>();

    public ItemCounterHud() { super("Item Counter", "How many gapples, pearls, arrows… you carry (item ids, comma separated)", false, 0.005f, 0.62f); }

    private List<Item> list() {
        if (!items.get().equals(cachedFor)) {
            cachedFor = items.get();
            list.clear();
            for (String id : cachedFor.split(",")) {
                id = id.trim().toLowerCase();
                if (id.isEmpty()) continue;
                Item it = Item.getByNameOrId(id.contains(":") ? id : "minecraft:" + id);
                if (it != null) list.add(it);
            }
        }
        return list;
    }

    @Override
    protected List<String> lines(boolean editing) {
        List<String> out = new ArrayList<String>();
        for (Item it : list()) {
            int n = 0;
            if (mc.thePlayer != null) {
                for (ItemStack st : mc.thePlayer.inventory.mainInventory) if (st != null && st.getItem() == it) n += st.stackSize;
            } else if (editing) n = 8;
            if (n == 0 && hideZero.on() && !editing) continue;
            out.add(n + "  " + new ItemStack(it).getDisplayName());
        }
        return out;
    }
}

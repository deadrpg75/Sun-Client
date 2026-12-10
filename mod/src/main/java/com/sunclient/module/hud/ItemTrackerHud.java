package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Counts how many of one item you gained (+) and lost (-) in your inventory over the last few seconds. */
public class ItemTrackerHud extends TextHud {
    private static final String[] ITEMS = {
            "diamond", "gold_ingot", "iron_ingot", "emerald", "ender_pearl", "golden_apple", "arrow", "bow",
            "gunpowder", "redstone", "ender_eye", "glowstone_dust", "ghast_tear", "blaze_rod", "string", "bone"};

    private final ModeSetting item = add(new ModeSetting("Item", ITEMS));
    private final NumberSetting window = add(new NumberSetting("Time window", 5, 1, 30, 1, "s"));
    private final BoolSetting showGain = add(new BoolSetting("Show gained (+)", true));
    private final BoolSetting showLoss = add(new BoolSetting("Show lost (-)", true));
    private final BoolSetting showTotal = add(new BoolSetting("Show total", false));

    private final List<long[]> changes = new ArrayList<long[]>();   // {millis, delta}
    private String tracked = "";
    private int lastCount = -1;

    public ItemTrackerHud() { super("Item Tracker", "Items gained (+) and lost (-) recently", false, 0.005f, 0.56f); }

    private static String idOf(ItemStack st) {
        Object key = Item.itemRegistry.getNameForObject(st.getItem());
        String s = String.valueOf(key);
        int colon = s.indexOf(':');
        return colon >= 0 ? s.substring(colon + 1) : s;
    }

    private int countTracked() {
        if (mc.thePlayer == null) return 0;
        int n = 0;
        for (ItemStack st : mc.thePlayer.inventory.mainInventory) {
            if (st != null && tracked.equals(idOf(st))) n += st.stackSize;
        }
        return n;
    }

    @Override
    public void onTick() {
        if (mc.thePlayer == null) return;
        String want = item.get();
        if (!want.equals(tracked)) {
            tracked = want;
            changes.clear();
            lastCount = -1;
        }
        int now = countTracked();
        if (lastCount >= 0 && now != lastCount) changes.add(new long[]{System.currentTimeMillis(), now - lastCount});
        lastCount = now;
        long cutoff = System.currentTimeMillis() - (long) (window.get() * 1000);
        for (int i = changes.size() - 1; i >= 0; i--) if (changes.get(i)[0] < cutoff) changes.remove(i);
    }

    @Override
    protected void onDisable() {
        changes.clear();
        lastCount = -1;
    }

    @Override
    protected List<String> lines(boolean editing) {
        String name = displayName(item.get());
        if (editing) {
            List<String> sample = new ArrayList<String>();
            if (showGain.on()) sample.add("+12 " + name);
            if (showLoss.on()) sample.add("-3 " + name);
            if (showTotal.on()) sample.add("Total: 14");
            return sample;
        }
        int gained = 0, lost = 0;
        for (long[] c : changes) {
            if (c[1] > 0) gained += c[1];
            else lost += -c[1];
        }
        List<String> out = new ArrayList<String>();
        if (showGain.on() && gained > 0) out.add("+" + gained + " " + name);
        if (showLoss.on() && lost > 0) out.add("-" + lost + " " + name);
        if (showTotal.on() && mc.thePlayer != null) out.add("Total: " + countTracked());
        return out.isEmpty() ? Collections.<String>emptyList() : out;
    }

    private static String displayName(String id) {
        StringBuilder sb = new StringBuilder();
        for (String part : id.split("_")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }
}

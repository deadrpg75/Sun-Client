package com.vortexclient.module.mods;

import com.vortexclient.VortexClient;
import com.vortexclient.module.setting.KeySetting;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.ActionSetting;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.NumberSetting;
import com.vortexclient.module.setting.TextSetting;
import net.minecraft.block.Block;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerPlayer;
import net.minecraft.item.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Sundial: puts your items into the hotbar slots you chose. Each of the 9 slots has a category (sword, blocks,
 * utility...), a priority (the order slots with the same category are filled in) and optionally specific items
 * that alone may go there. Runs only when you ask (the button on your inventory or the Sort key) and only while
 * your own inventory is open, one swap at a time with a delay, like you clicking yourself.
 */
public class HotbarSorter extends Module {
    public static HotbarSorter INSTANCE;

    public static final String[] CATEGORIES = {"Don't touch", "Sword", "Bow", "Fishing rod", "Blocks", "Cobwebs", "Healing",
            "Potions", "Utility", "Throwables", "Ender pearl", "Lava bucket", "Water bucket", "Pickaxe", "Axe", "Shovel", "Shears", "Arrows"};

    /** One hotbar slot's rule. */
    public static final class Slot {
        public String category = "Don't touch";
        public int priority = 1;                       // lower = filled first among slots with the same category
        public List<String> items = new ArrayList<String>();   // registry names; if set, only these go here
    }

    public final KeySetting key = add(new KeySetting("Sort key (inventory open)", VortexClient.SORT_HOTBAR));
    public final TextSetting layout = add(new TextSetting("Layout", ""));
    public final NumberSetting delay = add(new NumberSetting("Delay between moves", 80, 30, 300, 10, " ms"));
    public final BoolSetting onOpen = add(new BoolSetting("Sort when you open your inventory", false));
    public final ActionSetting edit = add(new ActionSetting("Hotbar layout", "Edit", new Runnable() {
        public void run() { mc.displayGuiScreen(new com.vortexclient.gui.SundialScreen(mc.currentScreen, HotbarSorter.this)); }
    }));

    private static final Gson GSON = new Gson();
    private Slot[] slots;
    private final List<int[]> queue = new ArrayList<int[]>();     // pending swaps {container slot, hotbar index}
    private long nextMove;

    public HotbarSorter() {
        super("Sundial", "Hotbar sorter: sorts your items into the slots you choose, when you ask", Category.MODS, false);
        withId("hotbar_sorter");
        INSTANCE = this;
    }

    // ------------------------------------------------------------------ layout

    public Slot[] slots() {
        if (slots == null) {
            try { slots = GSON.fromJson(layout.get(), Slot[].class); } catch (Exception ignored) {}
            if (slots == null || slots.length != 9) slots = defaults();
            for (Slot s : slots) if (s.items == null) s.items = new ArrayList<String>();
        }
        return slots;
    }

    public void saveLayout() { layout.set(GSON.toJson(slots())); }

    public void saveLayoutReset() { slots = null; saveLayout(); }

    /** A common Bedwars / duels layout to start from. */
    private static Slot[] defaults() {
        String[] cats = {"Sword", "Blocks", "Utility", "Healing", "Bow", "Utility", "Pickaxe", "Ender pearl", "Water bucket"};
        int[] prio = {1, 1, 2, 1, 1, 1, 1, 1, 1};
        Slot[] out = new Slot[9];
        for (int i = 0; i < 9; i++) { out[i] = new Slot(); out[i].category = cats[i]; out[i].priority = prio[i]; }
        return out;
    }

    // ------------------------------------------------------------------ matching

    public static String name(ItemStack s) {
        Object n = Item.itemRegistry.getNameForObject(s.getItem());
        return n == null ? "" : n.toString().replace("minecraft:", "");
    }

    public static boolean matches(String cat, ItemStack s) {
        Item i = s.getItem();
        Block b = i instanceof ItemBlock ? ((ItemBlock) i).getBlock() : null;
        if ("Sword".equals(cat)) return i instanceof ItemSword;
        if ("Bow".equals(cat)) return i instanceof ItemBow;
        if ("Fishing rod".equals(cat)) return i instanceof ItemFishingRod;
        if ("Cobwebs".equals(cat)) return b == Blocks.web;
        if ("Blocks".equals(cat)) return b != null && b != Blocks.web && b != Blocks.tnt && b != Blocks.ladder && b.isFullCube();
        if ("Healing".equals(cat)) return i instanceof ItemFood || i == Items.milk_bucket;
        if ("Potions".equals(cat)) return i instanceof ItemPotion;
        if ("Utility".equals(cat)) return i == Items.fire_charge || b == Blocks.tnt || i instanceof ItemMonsterPlacer || i == Items.compass
                || i == Items.flint_and_steel || b == Blocks.ladder;
        if ("Throwables".equals(cat)) return i == Items.snowball || i == Items.egg;
        if ("Ender pearl".equals(cat)) return i == Items.ender_pearl;
        if ("Lava bucket".equals(cat)) return i == Items.lava_bucket;
        if ("Water bucket".equals(cat)) return i == Items.water_bucket;
        if ("Pickaxe".equals(cat)) return i instanceof ItemPickaxe;
        if ("Axe".equals(cat)) return i instanceof ItemAxe;
        if ("Shovel".equals(cat)) return i instanceof ItemSpade;
        if ("Shears".equals(cat)) return i instanceof ItemShears;
        if ("Arrows".equals(cat)) return i == Items.arrow;
        return false;
    }

    private static boolean fits(Slot rule, ItemStack s) {
        if (s == null || s.getItem() == null) return false;
        if (!rule.items.isEmpty()) return rule.items.contains(name(s));
        return matches(rule.category, s);
    }

    /** Higher is better: the strongest sword or tool, the biggest stack of blocks... */
    private static double score(ItemStack s) {
        Item i = s.getItem();
        if (i instanceof ItemSword) return ((ItemSword) i).getDamageVsEntity() * 10 + (s.isItemEnchanted() ? 1 : 0);
        if (i instanceof ItemTool) return ((ItemTool) i).getToolMaterial().getEfficiencyOnProperMaterial() + (s.isItemEnchanted() ? 0.5 : 0);
        if (i == Items.golden_apple) return 100;
        return s.stackSize;
    }

    // ------------------------------------------------------------------ sorting

    public boolean busy() { return !queue.isEmpty(); }

    /** Plans the swaps for the open inventory. Returns how many moves it queued. */
    public int sort() {
        if (!(mc.currentScreen instanceof GuiInventory) || mc.thePlayer == null) return 0;
        Container c = mc.thePlayer.inventoryContainer;
        if (!(c instanceof ContainerPlayer)) return 0;
        queue.clear();
        // simulate the inventory (container slots 9..44: 9-35 main, 36-44 hotbar)
        ItemStack[] inv = new ItemStack[45];
        for (int k = 9; k < 45; k++) inv[k] = c.getSlot(k).getStack();
        boolean[] locked = new boolean[45];
        Slot[] rules = slots();
        Integer[] order = {0, 1, 2, 3, 4, 5, 6, 7, 8};
        // specific-item slots first, then by priority, then left to right
        Arrays.sort(order, new java.util.Comparator<Integer>() {
            public int compare(Integer a, Integer b) {
                Slot x = rules[a], y = rules[b];
                int sx = x.items.isEmpty() ? 1 : 0, sy = y.items.isEmpty() ? 1 : 0;
                if (sx != sy) return sx - sy;
                if (x.priority != y.priority) return x.priority - y.priority;
                return a - b;
            }
        });
        for (int h : order) {
            Slot rule = rules[h];
            if ("Don't touch".equals(rule.category) && rule.items.isEmpty()) { locked[36 + h] = true; continue; }
            int best = -1;
            double bestScore = -1;
            for (int k = 9; k < 45; k++) {
                if (locked[k] || !fits(rule, inv[k])) continue;
                double sc = score(inv[k]) + (k == 36 + h ? 0.001 : 0);   // ties: keep what's already there
                if (sc > bestScore) { bestScore = sc; best = k; }
            }
            if (best < 0) continue;
            int target = 36 + h;
            if (best != target) {
                queue.add(new int[]{best, h});
                ItemStack tmp = inv[target]; inv[target] = inv[best]; inv[best] = tmp;
            }
            locked[target] = true;
        }
        nextMove = 0;
        return queue.size();
    }

    @Override
    public void onTick() {
        if (queue.isEmpty()) return;
        if (!(mc.currentScreen instanceof GuiInventory)) { queue.clear(); return; }   // closed: stop
        long now = System.currentTimeMillis();
        if (now < nextMove) return;
        int[] m = queue.remove(0);
        // mode 2 = swap with hotbar slot (the same as hovering an item and pressing 1-9)
        mc.playerController.windowClick(mc.thePlayer.inventoryContainer.windowId, m[0], m[1], 2, mc.thePlayer);
        nextMove = now + delay.getInt();
    }
}

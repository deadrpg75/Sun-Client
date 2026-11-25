package com.vortexclient.gui;

import com.vortexclient.VortexClient;
import com.vortexclient.module.mods.HotbarSorter;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Sundial's layout editor: the 9 hotbar slots in a row; pick one, then its category, priority (which of several
 * slots with the same category fills first) and optionally the only items allowed there.
 */
public class SundialScreen extends VortexScreen {
    private static final String[] COMMON = {"diamond_sword", "iron_sword", "stone_sword", "wooden_sword", "bow", "arrow", "fishing_rod",
            "wool", "stained_hardened_clay", "planks", "end_stone", "obsidian", "web", "ladder", "tnt", "fire_charge", "egg", "snowball",
            "ender_pearl", "golden_apple", "cooked_beef", "potion", "milk_bucket", "lava_bucket", "water_bucket", "diamond_pickaxe",
            "iron_pickaxe", "stone_pickaxe", "diamond_axe", "iron_axe", "shears", "compass", "spawn_egg", "flint_and_steel"};
    private static final String[][] ICON = {{"Sword", "diamond_sword"}, {"Bow", "bow"}, {"Fishing rod", "fishing_rod"}, {"Blocks", "wool"},
            {"Cobwebs", "web"}, {"Healing", "golden_apple"}, {"Potions", "potion"}, {"Utility", "fire_charge"}, {"Throwables", "snowball"},
            {"Ender pearl", "ender_pearl"}, {"Lava bucket", "lava_bucket"}, {"Water bucket", "water_bucket"}, {"Pickaxe", "diamond_pickaxe"},
            {"Axe", "diamond_axe"}, {"Shovel", "diamond_shovel"}, {"Shears", "shears"}, {"Arrows", "arrow"}};

    private final HotbarSorter mod;
    private int sel;

    public SundialScreen(GuiScreen parent, HotbarSorter mod) {
        super(parent);
        this.mod = mod;
    }

    private static ItemStack stack(String name) {
        Item i = Item.getByNameOrId(name);
        return i == null ? null : new ItemStack(i);
    }

    private static String icon(HotbarSorter.Slot s) {
        if (!s.items.isEmpty()) return s.items.get(0);
        for (String[] p : ICON) if (p[0].equals(s.category)) return p[1];
        return null;
    }

    private void item(String name, float x, float y) {
        ItemStack st = name == null ? null : stack(name);
        if (st == null) return;
        GlStateManager.pushMatrix();
        GlStateManager.enableRescaleNormal();
        RenderHelper.enableGUIStandardItemLighting();
        mc.getRenderItem().renderItemAndEffectIntoGUI(st, Math.round(x), Math.round(y));
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
        com.vortexclient.util.HudState.clean();
    }

    @Override
    protected void render(float pt) {
        HotbarSorter.Slot[] slots = mod.slots();
        float top = header("Sundial", "Hotbar layout · sorts when you press Sort in your inventory");
        float pad = pad();
        float viewTop = top, viewH = height - top - 6;
        clip(0, viewTop, width, viewH);
        float y = top - scroll;

        // the hotbar
        float box = 34, gap = 4, rowW = 9 * box + 8 * gap, x0 = (width - rowW) / 2f;
        for (int i = 0; i < 9; i++) {
            final int idx = i;
            float bx = x0 + i * (box + gap);
            boolean over = hit(bx, y, box, box + 12, new Runnable() { public void run() { sel = idx; } });
            boolean on = sel == i;
            Theme.card(bx, y, box, box, 7, on ? Theme.ACCENT : RenderUtil.lerpColor(Theme.SURFACE, Theme.SURFACE_HI, fade("s" + i, over)));
            Text.draw(String.valueOf(i + 1), bx + 4, y + 3, 6.5f, Text.BOLD, on ? 0xFFFFFFFF : Theme.INK_SOFT);
            item(icon(slots[i]), bx + 9, y + 10);
            HotbarSorter.Slot s = slots[i];
            String label = !s.items.isEmpty() ? "Only " + s.items.size() : "Don't touch".equals(s.category) ? "—" : s.category;
            Text.centered(Text.trim(label, box + 6, 6, Text.MEDIUM), bx + box / 2f, y + box + 3, 6, Text.MEDIUM, on ? Theme.ACCENT : Theme.INK_SOFT);
            if (!"Don't touch".equals(s.category) && s.items.isEmpty() && sameCategory(slots, i) > 1)
                Text.draw("#" + s.priority, bx + box - 12, y + 3, 6.5f, Text.BOLD, on ? 0xFFFFFFFF : Theme.ACCENT);
        }
        y += box + 18;

        final HotbarSorter.Slot s = slots[sel];
        float pw = Math.min(460, width - pad * 2), px = (width - pw) / 2f;
        Text.draw("SLOT " + (sel + 1), px, y, 7, Text.BOLD, Theme.ACCENT);
        y += 12;

        // category chips
        Text.draw("Category", px, y, 8, Text.SEMIBOLD, Theme.INK);
        y += 12;
        float cx = px;
        for (final String c : HotbarSorter.CATEGORIES) {
            float w = Text.width(c, 7, Text.SEMIBOLD) + 14;
            if (cx + w > px + pw) { cx = px; y += 19; }
            boolean on = c.equals(s.category) && s.items.isEmpty();
            boolean over = hit(cx, y, w, 16, new Runnable() { public void run() { s.category = c; s.items.clear(); mod.saveLayout(); } });
            RenderUtil.roundedRect(cx, y, w, 16, 8, on ? Theme.ACCENT : RenderUtil.lerpColor(Theme.SURFACE_LO, Theme.SURFACE_HI, fade("c" + c, over)));
            Text.centered(c, cx + w / 2f, y + (16 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, on ? 0xFFFFFFFF : Theme.INK);
            cx += w + 3;
        }
        y += 26;

        // priority
        Text.draw("Priority", px, y + 3, 8, Text.SEMIBOLD, Theme.INK);
        float sx = px + pw - 70;
        button("pm", "−", sx, y, 20, 16, false, new Runnable() { public void run() { s.priority = Math.max(1, s.priority - 1); mod.saveLayout(); } });
        Text.centered(String.valueOf(s.priority), sx + 35, y + (16 - Text.height(8)) / 2f, 8, Text.BOLD, Theme.INK_STRONG);
        button("pp", "+", sx + 50, y, 20, 16, false, new Runnable() { public void run() { s.priority = Math.min(9, s.priority + 1); mod.saveLayout(); } });
        Text.draw("Several slots with the same category fill in priority order (1 first), e.g. utility in 6 first, then 2.",
                px, y + 19, 6.5f, Text.REGULAR, Theme.INK_SOFT);
        y += 34;

        // specific items
        Text.draw("Choose specific item(s)", px, y, 8, Text.SEMIBOLD, Theme.INK);
        Text.draw(s.items.isEmpty() ? "None: any item of the category goes here" : "Only these go in slot " + (sel + 1),
                px + Text.width("Choose specific item(s)", 8, Text.SEMIBOLD) + 8, y + 1, 7, Text.REGULAR, Theme.INK_SOFT);
        y += 13;
        float ix = px, cell = 22;
        for (final String n : COMMON) {
            if (stack(n) == null) continue;
            if (ix + cell > px + pw) { ix = px; y += cell + 3; }
            final boolean on = s.items.contains(n);
            boolean over = hit(ix, y, cell, cell, new Runnable() { public void run() {
                if (on) s.items.remove(n); else s.items.add(n);
                mod.saveLayout(); } });
            RenderUtil.roundedRect(ix, y, cell, cell, 5, on ? Theme.ACCENT : RenderUtil.lerpColor(Theme.SURFACE_LO, Theme.SURFACE_HI, fade("i" + n, over)));
            item(n, ix + 3, y + 3);
            ix += cell + 3;
        }
        y += cell + 10;
        if (!s.items.isEmpty()) {
            button("clear", "Clear items", px, y, 80, 16, false, new Runnable() { public void run() { s.items.clear(); mod.saveLayout(); } });
            y += 22;
        }
        button("reset", "Reset to the default layout", px, y, 150, 16, false, new Runnable() { public void run() {
            mod.layout.set(""); mod.saveLayoutReset(); } });
        y += 26;
        unclip();
        scrollMax = Math.max(0, (y + scroll) - (viewTop + viewH) + 12);
    }

    private static int sameCategory(HotbarSorter.Slot[] slots, int i) {
        int n = 0;
        for (HotbarSorter.Slot o : slots) if (o.items.isEmpty() && o.category.equals(slots[i].category)) n++;
        return n;
    }

    @Override
    public void onGuiClosed() {
        mod.saveLayout();
        VortexClient.config.save(VortexClient.modules);
    }
}

package com.sunclient.module.hud;

import com.sunclient.module.HudModule;
import com.sunclient.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Your inventory (the 27 slots above the hotbar) while you play. */
public final class InventoryHud extends HudModule {
    final Setting.Color background = add(new Setting.Color("Background", 0x70000000));
    final Setting.Bool hideEmpty = add(new Setting.Bool("Hide when empty", false));

    public InventoryHud() { super("inventory_hud", "Inventory HUD", "Shows your inventory while you play", false, 0.5, 0.02, 0.5, 0); }

    @Override public int width() { return 9 * 18 + 4; }
    @Override public int height() { return 3 * 18 + 4; }

    @Override public boolean empty() {
        if (!hideEmpty.on()) return false;
        Player p = Minecraft.getInstance().player;
        if (p == null) return true;
        for (int i = 9; i < 36; i++) if (!p.getInventory().getItem(i).isEmpty()) return false;
        return true;
    }

    @Override public void render(GuiGraphicsExtractor g, boolean preview) {
        box(g, width(), height(), background.argb());
        Player p = Minecraft.getInstance().player;
        if (p == null) return;
        for (int i = 0; i < 27; i++) {
            ItemStack st = p.getInventory().getItem(9 + i);
            if (st.isEmpty()) continue;
            int x = 3 + (i % 9) * 18, y = 3 + (i / 9) * 18;
            g.item(st, x, y);
            g.itemDecorations(Minecraft.getInstance().font, st, x, y);
        }
    }
}

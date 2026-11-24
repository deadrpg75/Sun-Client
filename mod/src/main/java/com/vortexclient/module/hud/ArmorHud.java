package com.vortexclient.module.hud;

import com.vortexclient.module.HudModule;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ModeSetting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Helmet → boots plus held item, with remaining durability. */
public class ArmorHud extends HudModule {
    private static final int ROW = 18;
    private final BoolSetting showHeld = add(new BoolSetting("Show held item", true));
    private final ModeSetting durability = add(new ModeSetting("Durability", "Value", "Percent", "Off"));

    public ArmorHud() { super("Armor HUD", "Armor and held item durability", true, 0.995f, 0.42f); }

    private List<ItemStack> items(boolean editing) {
        List<ItemStack> list = new ArrayList<ItemStack>();
        if (mc.thePlayer != null) {
            ItemStack[] armor = mc.thePlayer.inventory.armorInventory;
            for (int i = 3; i >= 0; i--) if (armor[i] != null) list.add(armor[i]);
            if (showHeld.on() && mc.thePlayer.getHeldItem() != null) list.add(mc.thePlayer.getHeldItem());
        }
        if (list.isEmpty() && editing) {
            list.add(new ItemStack(Items.diamond_helmet));
            list.add(new ItemStack(Items.diamond_chestplate));
            list.add(new ItemStack(Items.diamond_leggings));
            list.add(new ItemStack(Items.diamond_boots));
        }
        return list;
    }

    private String label(ItemStack s) {
        if (s.isItemStackDamageable()) {
            if (durability.is("Off")) return "";
            int left = s.getMaxDamage() - s.getItemDamage();
            return durability.is("Percent") ? Math.round(100f * left / s.getMaxDamage()) + "%" : String.valueOf(left);
        }
        return s.stackSize > 1 ? String.valueOf(s.stackSize) : "";
    }

    private int labelColor(ItemStack s) {
        if (!s.isItemStackDamageable()) return 0xFFFFFFFF;
        float pct = (s.getMaxDamage() - s.getItemDamage()) / (float) s.getMaxDamage();
        return pct > 0.6f ? 0xFF55FF55 : (pct > 0.3f ? 0xFFFFFF55 : 0xFFFF5555);
    }

    @Override
    public int getWidth(boolean editing) {
        List<ItemStack> items = items(editing);
        if (items.isEmpty()) return 0;
        int w = 0;
        for (ItemStack s : items) w = Math.max(w, mc.fontRendererObj.getStringWidth(label(s)));
        return w == 0 ? 16 : 16 + 4 + w;
    }

    @Override
    public int getHeight(boolean editing) {
        int n = items(editing).size();
        return n == 0 ? 0 : n * ROW - 2;
    }

    @Override
    public void render(boolean editing) {
        List<ItemStack> items = items(editing);
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        RenderHelper.enableGUIStandardItemLighting();
        for (int i = 0; i < items.size(); i++) {
            mc.getRenderItem().renderItemAndEffectIntoGUI(items.get(i), 0, i * ROW);
        }
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        for (int i = 0; i < items.size(); i++) {
            ItemStack s = items.get(i);
            mc.fontRendererObj.drawStringWithShadow(label(s), 20, i * ROW + 4, labelColor(s));
        }
        GlStateManager.disableBlend();
    }
}

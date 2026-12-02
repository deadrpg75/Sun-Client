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

/**
 * Your armour. "Hotbar" (default) is uku's Armor HUD (MIT, github.com/uku3lig/armor-hud, after BerdinskiyBear's):
 * hotbar slots next to the hotbar with durability bars and a bobbing warning when a piece is low. "Classic" is the
 * old list with the held item and remaining durability.
 */
public class ArmorHud extends HudModule {
    private static final int ROW = 18, SIZE = 22, STEP = 20;
    private static final net.minecraft.util.ResourceLocation WIDGETS = new net.minecraft.util.ResourceLocation("textures/gui/widgets.png");
    private static final net.minecraft.util.ResourceLocation WARNING = new net.minecraft.util.ResourceLocation("vortex", "textures/gui/armor_warn.png");
    private final ModeSetting style = add(new ModeSetting("Style", "Hotbar", "Classic"));
    private final BoolSetting attach = add(new BoolSetting("Next to the hotbar", true));
    private final ModeSetting orient = add(new ModeSetting("Orientation", "Horizontal", "Vertical"));
    private final BoolSetting warn = add(new BoolSetting("Low durability warning", true));
    private final BoolSetting showHeld = add(new BoolSetting("Show held item", true));
    private final ModeSetting durability = add(new ModeSetting("Durability", "Value", "Percent", "Off"));

    public ArmorHud() { super("Armor HUD", "Your armor by the hotbar with durability bars (or the classic list)", true, 0.995f, 0.42f); }

    private boolean hotbar() { return style.is("Hotbar"); }
    private boolean upright() { return orient.is("Vertical"); }

    /** Dragging it in the HUD editor unpins it from the hotbar; Reset pins it back. */
    @Override public void moved() { if (hotbar() && attach.on()) attach.set(false); }
    @Override public void resetPosition() { attach.set(true); super.resetPosition(); }

    private List<ItemStack> items(boolean editing) {
        List<ItemStack> list = new ArrayList<ItemStack>();
        if (mc.thePlayer != null) {
            ItemStack[] armor = mc.thePlayer.inventory.armorInventory;
            for (int i = 3; i >= 0; i--) if (armor[i] != null) list.add(armor[i]);
            if (!hotbar() && showHeld.on() && mc.thePlayer.getHeldItem() != null) list.add(mc.thePlayer.getHeldItem());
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
        if (hotbar()) return upright() ? SIZE : SIZE + (items.size() - 1) * STEP;
        int w = 0;
        for (ItemStack s : items) w = Math.max(w, mc.fontRendererObj.getStringWidth(label(s)));
        return w == 0 ? 16 : 16 + 4 + w;
    }

    @Override
    public int getHeight(boolean editing) {
        int n = items(editing).size();
        if (hotbar()) return n == 0 ? 0 : upright() ? SIZE + (n - 1) * STEP : SIZE;
        return n == 0 ? 0 : n * ROW - 2;
    }

    /** Hotbar style next to the hotbar: just left of it (like uku's). */
    @Override
    public int screenX(net.minecraft.client.gui.ScaledResolution sr, boolean editing) {
        if (!hotbar() || !attach.on()) return super.screenX(sr, editing);
        return sr.getScaledWidth() / 2 - 98 - scaledWidth(editing);
    }

    @Override
    public int screenY(net.minecraft.client.gui.ScaledResolution sr, boolean editing) {
        if (!hotbar() || !attach.on()) return super.screenY(sr, editing);
        return sr.getScaledHeight() - scaledHeight(editing);
    }

    /** Low: 10% or less left, or 20 uses or fewer (uku's defaults). */
    private static boolean low(ItemStack s) {
        if (s == null || !s.isItemStackDamageable()) return false;
        int max = s.getMaxDamage(), left = max - s.getItemDamage();
        return left <= max * 0.1 || left <= 20;
    }

    private final java.util.Random bob = new java.util.Random();

    private void renderHotbar(List<ItemStack> items) {
        boolean up = upright();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1f, 1f, 1f, 1f);
        mc.getTextureManager().bindTexture(WIDGETS);
        if (up) {
            // one slot box per piece, stacked (each box overlaps the next by its 2 px frame, as in the hotbar)
            for (int i = 0; i < items.size(); i++) {
                net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(0, i * STEP, 0, 0, SIZE - 3, SIZE, 256, 256);
                net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(SIZE - 3, i * STEP, 179, 0, 3, SIZE, 256, 256);
            }
        } else {
            int w = SIZE + (items.size() - 1) * STEP;
            net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(0, 0, 0, 0, w - 3, SIZE, 256, 256);
            net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(w - 3, 0, 179, 0, 3, SIZE, 256, 256);
        }
        GlStateManager.enableRescaleNormal();
        RenderHelper.enableGUIStandardItemLighting();
        for (int i = 0; i < items.size(); i++) {
            int ix = (up ? 0 : i * STEP) + 3, iy = (up ? i * STEP : 0) + 3;
            mc.getRenderItem().renderItemAndEffectIntoGUI(items.get(i), ix, iy);
            mc.getRenderItem().renderItemOverlays(mc.fontRendererObj, items.get(i), ix, iy);
        }
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        if (warn.on()) {
            GlStateManager.enableBlend();
            GlStateManager.color(1f, 1f, 1f, 1f);
            mc.getTextureManager().bindTexture(WARNING);
            for (int i = 0; i < items.size(); i++) {
                if (!low(items.get(i))) continue;
                int jig = bob.nextInt(3) - 1;
                // above the slot when horizontal, beside it (on the screen's inner side) when vertical
                boolean onRight = x > 0.66f;
                int wx = up ? (onRight ? -10 + jig : SIZE + 2 + jig) : i * STEP + (SIZE - 8) / 2;
                int wy = up ? i * STEP + (SIZE - 8) / 2 : -10 + jig + 1;
                net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(wx, wy, 0, 0, 8, 8, 8, 8);
            }
        }
        GlStateManager.disableBlend();
    }

    @Override
    public void render(boolean editing) {
        List<ItemStack> items = items(editing);
        if (hotbar()) { renderHotbar(items); return; }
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

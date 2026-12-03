package com.vortexclient.module.hud;

import com.vortexclient.module.setting.KeySetting;
import com.vortexclient.VortexClient;
import com.vortexclient.gui.RenderUtil;
import com.vortexclient.module.HudModule;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ModeSetting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Keyboard;

/**
 * Your inventory on screen without opening it. "Always on", or shown with a key (toggle or hold) set in
 * Controls under "Inventory HUD". It's only a HUD, so you keep moving and looking around while it shows.
 */
public class InventoryHud extends HudModule {
    public static InventoryHud INSTANCE;
    private static final int SLOT = 18, PAD = 4;

    public final KeySetting key = add(new KeySetting("Show / hide key", VortexClient.INVENTORY_HUD));
    public final ModeSetting show = add(new ModeSetting("Show", "Toggle with key", "Hold key", "Always on"));
    private final ModeSetting background = add(new ModeSetting("Background", "Dark", "Slots only", "None"));
    private final BoolSetting hotbar = add(new BoolSetting("Include hotbar", false));
    private final BoolSetting hideEmpty = add(new BoolSetting("Hide when empty", false));

    private boolean toggled;

    public InventoryHud() {
        super("Inventory HUD", "Shows your inventory while you play (key in its options)", true, 0.5f, 0.02f);
        INSTANCE = this;
    }

    /** The toggle key was pressed in game. */
    public void onKey() {
        if (isEnabled() && show.is("Toggle with key")) toggled = !toggled;
    }

    private boolean visible(boolean editing) {
        if (editing) return true;
        if (mc.thePlayer == null) return false;
        if (show.is("Always on")) return !hideEmpty.on() || !empty();
        if (show.is("Hold key")) {
            int key = VortexClient.INVENTORY_HUD.getKeyCode();
            return key > 0 && key < 256 && Keyboard.isKeyDown(key) && mc.currentScreen == null;
        }
        return toggled;
    }

    private boolean empty() {
        for (int i = 9; i < 36; i++) if (mc.thePlayer.inventory.mainInventory[i] != null) return false;
        return true;
    }

    private int rows() { return hotbar.on() ? 4 : 3; }

    private boolean panel() { return background.is("Dark"); }

    @Override
    public int getWidth(boolean editing) {
        return visible(editing) ? 9 * SLOT + (panel() ? 2 * PAD : 0) : 0;
    }

    @Override
    public int getHeight(boolean editing) {
        if (!visible(editing)) return 0;
        return rows() * SLOT + (hotbar.on() ? 4 : 0) + (panel() ? 2 * PAD : 0);
    }

    private ItemStack stack(int slot, boolean editing) {
        if (mc.thePlayer != null) {
            ItemStack s = mc.thePlayer.inventory.mainInventory[slot];
            if (s != null || !editing) return s;
        }
        if (!editing) return null;
        switch (slot) {       // a sample inventory for the HUD editor
            case 9: return new ItemStack(Blocks.wool, 64, 14);
            case 10: return new ItemStack(Items.ender_pearl, 4);
            case 12: return new ItemStack(Items.golden_apple, 6);
            case 13: return new ItemStack(Items.arrow, 32);
            case 18: return new ItemStack(Blocks.planks, 48);
            case 20: return new ItemStack(Items.water_bucket);
            case 27: return new ItemStack(Items.iron_pickaxe);
            case 30: return new ItemStack(Blocks.tnt, 2);
            case 0: return new ItemStack(Items.diamond_sword);
            case 1: return new ItemStack(Items.bow);
            default: return null;
        }
    }

    @Override
    public void render(boolean editing) {
        int w = getWidth(editing), h = getHeight(editing);
        int ox = panel() ? PAD : 0, oy = panel() ? PAD : 0;
        if (panel()) RenderUtil.roundedRect(0, 0, w, h, 5, 0x9A0E1014);

        // slot squares
        if (!background.is("None")) {
            for (int r = 0; r < rows(); r++) {
                for (int c = 0; c < 9; c++) {
                    float x = ox + c * SLOT + 1, y = oy + rowY(r) + 1;
                    RenderUtil.rect(x, y, SLOT - 2, SLOT - 2, panel() ? 0x24FFFFFF : 0x70101014);
                }
            }
        }

        GlStateManager.enableRescaleNormal();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        RenderHelper.enableGUIStandardItemLighting();
        for (int r = 0; r < rows(); r++) {
            for (int c = 0; c < 9; c++) {
                ItemStack s = stack(slot(r, c), editing);
                if (s == null) continue;
                int x = ox + c * SLOT + 1, y = oy + rowY(r) + 1;
                mc.getRenderItem().renderItemAndEffectIntoGUI(s, x, y);
                mc.getRenderItem().renderItemOverlayIntoGUI(mc.fontRendererObj, s, x, y, null);
            }
        }
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    /** Rows 0..2 are the main inventory (slots 9..35); row 3 is the hotbar, a little apart like in the real inventory. */
    private static int slot(int row, int col) { return row < 3 ? 9 + row * 9 + col : col; }

    private static int rowY(int row) { return row < 3 ? row * SLOT : 3 * SLOT + 4; }
}

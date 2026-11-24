package com.vortexclient.module.hud;

import com.vortexclient.module.HudModule;
import com.vortexclient.module.setting.BoolSetting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Active potion effects with icon, level and time left. */
public class PotionHud extends HudModule {
    private static final ResourceLocation INVENTORY = new ResourceLocation("textures/gui/container/inventory.png");
    private static final int ROW = 22;
    private final BoolSetting icons = add(new BoolSetting("Show icons", true));

    public PotionHud() { super("Potion Effects", "Active effects and time left", true, 0.005f, 0.40f); }

    private List<PotionEffect> effects(boolean editing) {
        List<PotionEffect> list = new ArrayList<PotionEffect>();
        if (mc.thePlayer != null) list.addAll(mc.thePlayer.getActivePotionEffects());
        if (list.isEmpty() && editing) {
            list.add(new PotionEffect(Potion.moveSpeed.id, 20 * 90, 1));
            list.add(new PotionEffect(Potion.damageBoost.id, 20 * 45, 0));
        }
        return list;
    }

    private String name(PotionEffect e) {
        Potion p = Potion.potionTypes[e.getPotionID()];
        String name = I18n.format(p.getName());
        if (e.getAmplifier() > 0) name += " " + I18n.format("enchantment.level." + (e.getAmplifier() + 1));
        return name;
    }

    private int textX() { return icons.on() ? 20 : 0; }

    @Override
    public int getWidth(boolean editing) {
        List<PotionEffect> list = effects(editing);
        if (list.isEmpty()) return 0;
        int w = 0;
        for (PotionEffect e : list) {
            w = Math.max(w, mc.fontRendererObj.getStringWidth(name(e)));
            w = Math.max(w, mc.fontRendererObj.getStringWidth(Potion.getDurationString(e)));
        }
        return textX() + w;
    }

    @Override
    public int getHeight(boolean editing) {
        int n = effects(editing).size();
        return n == 0 ? 0 : n * ROW - 4;
    }

    @Override
    public void render(boolean editing) {
        List<PotionEffect> list = effects(editing);
        GlStateManager.enableBlend();
        for (int i = 0; i < list.size(); i++) {
            PotionEffect e = list.get(i);
            Potion p = Potion.potionTypes[e.getPotionID()];
            int y = i * ROW;
            if (icons.on() && p.hasStatusIcon()) {
                int idx = p.getStatusIconIndex();
                GlStateManager.color(1f, 1f, 1f, 1f);
                mc.getTextureManager().bindTexture(INVENTORY);
                mc.ingameGUI.drawTexturedModalRect(0, y, (idx % 8) * 18, 198 + (idx / 8) * 18, 18, 18);
            }
            mc.fontRendererObj.drawStringWithShadow(name(e), textX(), y, 0xFFFFFFFF);
            mc.fontRendererObj.drawStringWithShadow(Potion.getDurationString(e), textX(), y + 10, 0xFFAAAAAA);
        }
        GlStateManager.disableBlend();
    }
}

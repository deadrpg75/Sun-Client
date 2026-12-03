package com.vortexclient.module.hud;

import com.vortexclient.gui.RenderUtil;
import com.vortexclient.module.HudModule;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ModeSetting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Every active potion effect with its icon, level and time left. Card style adds a panel per effect in the
 * potion's own colour with a bar that runs down as the effect wears off; effects about to run out blink.
 */
public class PotionHud extends HudModule {
    private static final ResourceLocation INVENTORY = new ResourceLocation("textures/gui/container/inventory.png");
    private final ModeSetting style = add(new ModeSetting("Style", "Cards", "Compact", "Text only"));
    private final ModeSetting order = add(new ModeSetting("Sort by", "Time left", "Newest", "Name"));
    private final BoolSetting colored = add(new BoolSetting("Potion colour names", true));
    private final BoolSetting showLevel = add(new BoolSetting("Show level", true));
    private final BoolSetting blink = add(new BoolSetting("Blink when ending", true));
    private final BoolSetting bar = add(new BoolSetting("Time bar", true));

    /** Longest duration seen per effect, so the bar knows what "full" is. */
    private final Map<Integer, Integer> full = new HashMap<Integer, Integer>();

    public PotionHud() { super("Potion Effects", "Every active effect with its icon and time left", true, 0.005f, 0.55f); }

    private boolean cards() { return style.is("Cards"); }

    private boolean icons() { return !style.is("Text only"); }

    private int row() { return cards() ? 24 : 20; }

    private List<PotionEffect> effects(boolean editing) {
        List<PotionEffect> list = new ArrayList<PotionEffect>();
        if (mc.thePlayer != null) list.addAll(mc.thePlayer.getActivePotionEffects());
        if (list.isEmpty() && editing) {
            list.add(new PotionEffect(Potion.moveSpeed.id, 20 * 90, 1));
            list.add(new PotionEffect(Potion.damageBoost.id, 20 * 45, 0));
            list.add(new PotionEffect(Potion.fireResistance.id, 20 * 8, 0));
        }
        // the bar: remember the longest time seen for each effect (re-drinking resets it)
        for (PotionEffect e : list) {
            Integer seen = full.get(e.getPotionID());
            if (seen == null || e.getDuration() > seen) full.put(e.getPotionID(), e.getDuration());
        }
        if (mc.thePlayer != null && !editing) full.keySet().retainAll(ids(list));
        if (order.is("Time left")) {
            Collections.sort(list, new Comparator<PotionEffect>() {
                public int compare(PotionEffect a, PotionEffect b) { return b.getDuration() - a.getDuration(); }
            });
        } else if (order.is("Name")) {
            Collections.sort(list, new Comparator<PotionEffect>() {
                public int compare(PotionEffect a, PotionEffect b) { return name(a).compareToIgnoreCase(name(b)); }
            });
        }
        return list;
    }

    private static List<Integer> ids(List<PotionEffect> list) {
        List<Integer> ids = new ArrayList<Integer>();
        for (PotionEffect e : list) ids.add(e.getPotionID());
        return ids;
    }

    private String name(PotionEffect e) {
        Potion p = Potion.potionTypes[e.getPotionID()];
        String name = I18n.format(p.getName());
        if (showLevel.on() && e.getAmplifier() > 0) name += " " + I18n.format("enchantment.level." + (e.getAmplifier() + 1));
        return name;
    }

    private static String time(PotionEffect e) {
        return e.getIsPotionDurationMax() || e.getDuration() > 20 * 60 * 60 * 9 ? "∞" : Potion.getDurationString(e);
    }

    private int textX() { return icons() ? (cards() ? 24 : 20) : (cards() ? 5 : 0); }

    @Override
    public int getWidth(boolean editing) {
        List<PotionEffect> list = effects(editing);
        if (list.isEmpty()) return 0;
        int w = 0;
        for (PotionEffect e : list) {
            w = Math.max(w, mc.fontRendererObj.getStringWidth(name(e)));
            w = Math.max(w, mc.fontRendererObj.getStringWidth(time(e)));
        }
        return textX() + w + (cards() ? 6 : 0);
    }

    @Override
    public int getHeight(boolean editing) {
        int n = effects(editing).size();
        return n == 0 ? 0 : n * row() - (cards() ? 2 : 2);
    }

    @Override
    public void render(boolean editing) {
        List<PotionEffect> list = effects(editing);
        int width = getWidth(editing);
        long now = System.currentTimeMillis();
        GlStateManager.enableBlend();
        for (int i = 0; i < list.size(); i++) {
            PotionEffect e = list.get(i);
            Potion p = Potion.potionTypes[e.getPotionID()];
            int y = i * row();
            int tint = 0xFF000000 | p.getLiquidColor();
            // under 10 s left: fade in and out
            float alpha = 1f;
            if (blink.on() && !e.getIsPotionDurationMax() && e.getDuration() < 200)
                alpha = 0.45f + 0.55f * (0.5f + 0.5f * (float) Math.cos(now / 160.0));

            if (cards()) {
                RenderUtil.roundedRect(0, y, width, 22, 4, RenderUtil.withAlpha(0xFF101216, 0.62f * alpha));
                RenderUtil.roundedRect(0, y + 3, 2, 16, 1, RenderUtil.withAlpha(tint, alpha));
                if (bar.on()) {
                    Integer max = full.get(e.getPotionID());
                    float f = e.getIsPotionDurationMax() || max == null || max <= 0 ? 1f : Math.min(1f, e.getDuration() / (float) max);
                    RenderUtil.rect(4, y + 20, (width - 8), 1, 0x30FFFFFF);
                    RenderUtil.rect(4, y + 20, (width - 8) * f, 1, RenderUtil.withAlpha(tint, 0.9f * alpha));
                }
            }
            int iconX = cards() ? 4 : 0, iconY = cards() ? y + 2 : y;
            if (icons() && p.hasStatusIcon()) {
                int idx = p.getStatusIconIndex();
                GlStateManager.enableTexture2D();
                GlStateManager.enableBlend();
                GlStateManager.color(1f, 1f, 1f, alpha);
                mc.getTextureManager().bindTexture(INVENTORY);
                // at depth 0: ingameGUI draws at -90, which the card behind would hide
                net.minecraft.client.gui.Gui.drawModalRectWithCustomSizedTexture(iconX, iconY, (idx % 8) * 18, 198 + (idx / 8) * 18, 18, 18, 256, 256);
            }
            int a = Math.max(4, Math.round(alpha * 255)) << 24;
            int nameColor = colored.on() ? lighten(p.getLiquidColor()) : 0xFFFFFF;
            int ty = cards() ? y + 2 : y;
            mc.fontRendererObj.drawStringWithShadow(name(e), textX(), ty, a | nameColor);
            int timeColor = !e.getIsPotionDurationMax() && e.getDuration() < 200 ? 0xFF6B6B : 0xB8B8B8;
            mc.fontRendererObj.drawStringWithShadow(time(e), textX(), ty + 10, a | timeColor);
        }
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.disableBlend();
    }

    /** Potion colours are often dark (Weakness, Blindness); lift them so the name stays readable. */
    private static int lighten(int rgb) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        r = r + (255 - r) * 45 / 100;
        g = g + (255 - g) * 45 / 100;
        b = b + (255 - b) * 45 / 100;
        return (r << 16) | (g << 8) | b;
    }
}

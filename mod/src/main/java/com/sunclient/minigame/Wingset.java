package com.sunclient.minigame;

import com.sunclient.config.ClientSettings;
import com.sunclient.cosmetic.Catalog;
import com.sunclient.cosmetic.Cosmetic;
import com.sunclient.cosmetic.Slot;

import java.util.ArrayList;
import java.util.List;

/** What you fly with in Flappy Blocks and Ghost Glide: the elytra, or any wings you own (Q / E before you start). */
final class Wingset {
    private Wingset() {}

    static List<Cosmetic> choices() {
        List<Cosmetic> l = new ArrayList<Cosmetic>();
        l.add(null);
        for (Cosmetic c : Catalog.of(Slot.WINGS)) if (Catalog.owned(c)) l.add(c);
        return l;
    }

    /** null = the elytra. */
    static Cosmetic current() {
        String id = ClientSettings.get().gameWings;
        if (id == null || id.isEmpty()) return null;
        for (Cosmetic c : choices()) if (c != null && c.id.equals(id)) return c;
        return null;
    }

    static String name() { Cosmetic c = current(); return c == null ? "Elytra" : c.name; }

    static void next(int dir) {
        List<Cosmetic> l = choices();
        int i = l.indexOf(current());
        Cosmetic c = l.get(((i + dir) % l.size() + l.size()) % l.size());
        ClientSettings s = ClientSettings.get();
        s.gameWings = c == null ? "" : c.id;
        s.save();
        GameSound.play("flap", 0.3f, 1.4f);
    }

    /** The line under the start panel. */
    static void draw(net.minecraft.client.gui.GuiScreen s, int y) {
        if (Catalog.SOON) return;
        net.minecraft.client.gui.FontRenderer fr = net.minecraft.client.Minecraft.getMinecraft().fontRendererObj;
        String t = "§7Wings: §f< " + name() + " >  §7(Q / E)";
        fr.drawStringWithShadow(t, s.width / 2f - fr.getStringWidth(t) / 2f, y, 0xFFFFFF);
    }
}

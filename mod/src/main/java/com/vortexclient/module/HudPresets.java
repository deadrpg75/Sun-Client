package com.vortexclient.module;

import com.vortexclient.VortexClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

import java.util.ArrayList;
import java.util.List;

/**
 * HUD presets in Solar Mods (Minimalist, PvP, Bedwars, Info, None): they only switch HUD elements on or off and put
 * them in place; every other Solar mod keeps your choice. Columns stack from a corner, one under the other.
 */
public final class HudPresets {
    private HudPresets() {}

    public static final class Preset {
        public final String name, about;
        public final int color;
        final List<Object[]> columns = new ArrayList<Object[]>();   // {x fraction, right?, ids...}
        Preset(String name, String about, int color) { this.name = name; this.about = about; this.color = color; }
        Preset left(String... ids) { columns.add(new Object[]{false, ids}); return this; }
        Preset right(String... ids) { columns.add(new Object[]{true, ids}); return this; }
    }

    public static final List<Preset> ALL = new ArrayList<Preset>();
    /** The last one picked (shown selected), "" for none. */
    public static String active = "";

    static {
        ALL.add(new Preset("Minimalist", "FPS in the corner and your armour by the hotbar.", 0xFF8E8E93)
                .left("fps").right("armor_hud"));
        ALL.add(new Preset("PvP", "FPS, ping, keystrokes, CPS, combo and reach, armour and potions.", 0xFFFF453A)
                .left("fps", "ping", "cps", "keystrokes", "combo_counter", "reach_display").right("potion_effects", "armor_hud"));
        ALL.add(new Preset("Bedwars", "FPS, ping, keystrokes, coordinates and compass, armour and potions.", 0xFFFF9F0A)
                .left("fps", "ping", "keystrokes", "coordinates", "direction").right("potion_effects", "armor_hud"));
        ALL.add(new Preset("Info", "Everything at a glance: FPS, ping, memory, server, clock, speed and more.", 0xFF5E8FB3)
                .left("fps", "ping", "memory", "server_address", "pack_display").right("coordinates", "direction", "speed", "day_counter", "clock", "armor_hud"));
        ALL.add(new Preset("None", "Every HUD element off.", 0xFF3A3A3C));
    }

    private static HudModule hud(String id) {
        for (HudModule h : VortexClient.modules.hud()) if (h.getId().equals(id)) return h;
        return null;
    }

    public static void apply(Preset p) {
        for (HudModule h : VortexClient.modules.hud()) if (!"scoreboard".equals(h.getId())) h.setEnabled(false);
        ScaledResolution sr = new ScaledResolution(Minecraft.getMinecraft());
        float sw = sr.getScaledWidth(), sh = sr.getScaledHeight();
        for (Object[] c : p.columns) {
            boolean right = (Boolean) c[0];
            float y = 3;
            for (String id : (String[]) c[1]) {
                HudModule h = hud(id);
                if (h == null) continue;
                h.setEnabled(true);
                h.scale.reset();
                int w = h.scaledWidth(true), hh = h.scaledHeight(true);
                h.x = right ? (sw - w - 3) / sw : 3 / sw;
                h.y = y / sh;
                y += hh + 3;
            }
        }
        active = p.name;
        VortexClient.config.save(VortexClient.modules);
    }
}

package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;

/** The player list (Tab): size, background, ping style, header / footer and your own name. Hook: MixinTabEditor. */
public class TabEditor extends Module {
    public static TabEditor INSTANCE;
    public final NumberSetting scale = add(new NumberSetting("Size", 100, 50, 150, 5, "%"));
    public final NumberSetting background = add(new NumberSetting("Background opacity", 100, 0, 200, 10, "%"));
    public final ModeSetting ping = add(new ModeSetting("Ping", "Bars", "Number", "Coloured number", "Hidden"));
    public final BoolSetting header = add(new BoolSetting("Show header", true));
    public final BoolSetting footer = add(new BoolSetting("Show footer", true));
    public final BoolSetting heads = add(new BoolSetting("Player heads", true));
    public final BoolSetting highlight = add(new BoolSetting("Highlight yourself", true));
    public final ColorSetting highlightColor = add(new ColorSetting("Your name colour", 0xFFFFC44D));

    public TabEditor() {
        super("Tab Editor", "Resize and restyle the Tab player list: ping as numbers, background, header and footer", Category.MODS, false);
        withId("tab_editor");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled(); }

    /** Background colour with the opacity setting applied. */
    public int bg(int argb) {
        int a = Math.min(255, Math.round(((argb >>> 24) & 0xFF) * background.getFloat() / 100f));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** Minecraft's § code closest to the highlight colour. */
    public String highlightCode() {
        int c = highlightColor.get(), r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        String[] codes = {"§c", "§6", "§e", "§a", "§b", "§9", "§d", "§f"};
        int[][] rgb = {{255, 85, 85}, {255, 170, 0}, {255, 255, 85}, {85, 255, 85}, {85, 255, 255}, {85, 85, 255}, {255, 85, 255}, {255, 255, 255}};
        int best = 0, bd = Integer.MAX_VALUE;
        for (int i = 0; i < codes.length; i++) {
            int d = (r - rgb[i][0]) * (r - rgb[i][0]) + (g - rgb[i][1]) * (g - rgb[i][1]) + (b - rgb[i][2]) * (b - rgb[i][2]);
            if (d < bd) { bd = d; best = i; }
        }
        return codes[best];
    }
}

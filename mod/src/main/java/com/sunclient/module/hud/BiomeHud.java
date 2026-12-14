package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import net.minecraft.util.BlockPos;

import java.util.Collections;
import java.util.List;

/** The biome you're standing in. */
public class BiomeHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("Biome: [biome]");
    private final BoolSetting showLabel = add(new BoolSetting("Show label", false));
    private final BoolSetting showTemp = add(new BoolSetting("Show temperature", false));
    private final BoolSetting colorName = add(new BoolSetting("Color by biome", false));

    public BiomeHud() { super("Biome", "The biome you're standing in", false, 0.995f, 0.30f); }

    @Override
    protected List<String> lines(boolean editing) {
        net.minecraft.world.biome.BiomeGenBase b = mc.theWorld == null || mc.thePlayer == null ? null
                : mc.theWorld.getBiomeGenForCoords(new BlockPos(mc.thePlayer));
        String name = b == null ? "Forest" : b.biomeName;
        if (colorName.on()) name = nearestCode(b == null ? 0x056621 : b.color) + name + "\u00a7r";
        if (showTemp.on()) name += " (" + (b == null ? "0.7" : String.format("%.1f", b.temperature)) + ")";
        return Collections.singletonList(shaped(showLabel.on() ? "Biome: " + name : name, "biome", name));
    }

    /** The chat colour code closest to the biome's map colour. */
    private static String nearestCode(int rgb) {
        int[] pal = {0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};
        String codes = "123456789abcdef";
        int best = 0; long bd = Long.MAX_VALUE;
        for (int i = 0; i < pal.length; i++) {
            int dr = (pal[i] >> 16 & 255) - (rgb >> 16 & 255), dg = (pal[i] >> 8 & 255) - (rgb >> 8 & 255), db = (pal[i] & 255) - (rgb & 255);
            long d = (long) dr * dr + dg * dg + db * db;
            if (d < bd) { bd = d; best = i; }
        }
        return "\u00a7" + codes.charAt(best);
    }
}

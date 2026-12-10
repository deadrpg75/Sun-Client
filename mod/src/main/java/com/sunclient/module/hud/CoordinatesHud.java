package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CoordinatesHud extends TextHud {
    private final BoolSetting showFacing = add(new BoolSetting("Show facing", true));
    private final BoolSetting showBiome = add(new BoolSetting("Show biome", false));
    private final BoolSetting wholeNumbers = add(new BoolSetting("Whole numbers", false));

    public CoordinatesHud() { super("Coordinates", "XYZ position and direction", false, 0.005f, 0.23f); }

    @Override
    protected List<String> lines(boolean editing) {
        List<String> out = new ArrayList<String>();
        String fmt = wholeNumbers.on() ? "%.0f" : "%.1f";
        if (mc.thePlayer == null) {
            if (!editing) return Collections.emptyList();
            out.add("X: " + String.format(fmt, 0.0));
            out.add("Y: " + String.format(fmt, 64.0));
            out.add("Z: " + String.format(fmt, 0.0));
            if (showFacing.on()) out.add("Facing: North");
            if (showBiome.on()) out.add("Biome: Plains");
            return out;
        }
        out.add("X: " + String.format(fmt, mc.thePlayer.posX));
        out.add("Y: " + String.format(fmt, mc.thePlayer.posY));
        out.add("Z: " + String.format(fmt, mc.thePlayer.posZ));
        if (showFacing.on()) {
            String f = mc.thePlayer.getHorizontalFacing().getName();
            out.add("Facing: " + Character.toUpperCase(f.charAt(0)) + f.substring(1));
        }
        if (showBiome.on() && mc.theWorld != null) {
            out.add("Biome: " + mc.theWorld.getBiomeGenForCoords(new net.minecraft.util.BlockPos(mc.thePlayer)).biomeName);
        }
        return out;
    }
}

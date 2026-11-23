package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;
import com.vortexclient.module.setting.BoolSetting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CoordinatesHud extends TextHud {
    private final BoolSetting showFacing = add(new BoolSetting("Show facing", true));

    public CoordinatesHud() { super("Coordinates", "XYZ position and direction", false, 0.005f, 0.23f); }

    @Override
    protected List<String> lines(boolean editing) {
        List<String> out = new ArrayList<String>();
        if (mc.thePlayer == null) {
            if (!editing) return Collections.emptyList();
            out.add("X: 0.0");
            out.add("Y: 64.0");
            out.add("Z: 0.0");
            if (showFacing.on()) out.add("Facing: North");
            return out;
        }
        out.add(String.format("X: %.1f", mc.thePlayer.posX));
        out.add(String.format("Y: %.1f", mc.thePlayer.posY));
        out.add(String.format("Z: %.1f", mc.thePlayer.posZ));
        if (showFacing.on()) {
            String f = mc.thePlayer.getHorizontalFacing().getName();
            out.add("Facing: " + Character.toUpperCase(f.charAt(0)) + f.substring(1));
        }
        return out;
    }
}

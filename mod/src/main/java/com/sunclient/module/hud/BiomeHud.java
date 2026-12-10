package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import net.minecraft.util.BlockPos;

import java.util.Collections;
import java.util.List;

/** The biome you're standing in. */
public class BiomeHud extends TextHud {
    private final BoolSetting showLabel = add(new BoolSetting("Show label", false));

    public BiomeHud() { super("Biome", "The biome you're standing in", false, 0.995f, 0.30f); }

    @Override
    protected List<String> lines(boolean editing) {
        String name = mc.theWorld == null || mc.thePlayer == null ? "Forest"
                : mc.theWorld.getBiomeGenForCoords(new BlockPos(mc.thePlayer)).biomeName;
        return Collections.singletonList(showLabel.on() ? "Biome: " + name : name);
    }
}

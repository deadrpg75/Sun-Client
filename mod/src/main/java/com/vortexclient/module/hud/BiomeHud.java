package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;
import net.minecraft.util.BlockPos;

import java.util.Collections;
import java.util.List;

/** The biome you're standing in. */
public class BiomeHud extends TextHud {
    public BiomeHud() { super("Biome", "The biome you're standing in", false, 0.995f, 0.30f); }

    @Override
    protected List<String> lines(boolean editing) {
        if (mc.theWorld == null || mc.thePlayer == null) return Collections.singletonList("Forest");
        return Collections.singletonList(mc.theWorld.getBiomeGenForCoords(new BlockPos(mc.thePlayer)).biomeName);
    }
}

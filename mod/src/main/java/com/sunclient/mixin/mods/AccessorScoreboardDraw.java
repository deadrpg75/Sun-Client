package com.sunclient.mixin.mods;

import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.scoreboard.ScoreObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** GuiIngame.renderScoreboard is protected on Forge and private on Legacy Fabric; this reaches it on both. */
@Mixin(GuiIngame.class)
public interface AccessorScoreboardDraw {
    @Invoker("renderScoreboard") void sun$renderScoreboard(ScoreObjective objective, ScaledResolution sr);
}

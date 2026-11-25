package com.vortexclient.mixin.mods;

import com.vortexclient.module.hud.ScoreboardHud;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.scoreboard.ScoreObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands the sidebar scoreboard to the Scoreboard mod (drawn with the rest of the Vortex HUD) when it is on. */
@Mixin(GuiIngame.class)
public abstract class MixinGuiIngameScoreboard {
    @Inject(method = "renderScoreboard", at = @At("HEAD"), cancellable = true)
    private void vortex$scoreboard(ScoreObjective objective, ScaledResolution res, CallbackInfo ci) {
        ScoreboardHud s = ScoreboardHud.INSTANCE;
        if (s != null && s.isEnabled()) ci.cancel();
    }
}

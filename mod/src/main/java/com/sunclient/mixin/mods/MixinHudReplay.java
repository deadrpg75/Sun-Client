package com.sunclient.mixin.mods;

import com.sunclient.util.HudReplay;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.scoreboard.ScoreObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Solar Flare → the scoreboard is recorded at the HUD refresh rate and replayed in between (see HudReplay). */
@Mixin(GuiIngame.class)
public abstract class MixinHudReplay {
    @Shadow protected abstract void renderScoreboard(ScoreObjective objective, ScaledResolution sr);

    private static boolean sun$inside;

    @Inject(method = "renderScoreboard", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$replay(final ScoreObjective objective, final ScaledResolution sr, CallbackInfo ci) {
        if (sun$inside || !HudReplay.on()) return;
        ci.cancel();
        sun$inside = true;
        try {
            HudReplay.SCOREBOARD.draw(new Runnable() { public void run() { renderScoreboard(objective, sr); } });
        } finally { sun$inside = false; }
    }
}

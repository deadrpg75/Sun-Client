package com.sunclient.mixin.mods;

import com.sunclient.module.mods.BossBar;
import net.minecraft.client.gui.GuiIngame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skips vanilla's boss bar drawing while the Boss Bar module is off. */
@Mixin(GuiIngame.class)
public abstract class MixinBossBar {
    @Inject(method = "renderBossHealth", at = @At("HEAD"), cancellable = true)
    private void sun$bossBar(CallbackInfo ci) {
        BossBar m = BossBar.INSTANCE;
        if (m != null && !m.isEnabled()) ci.cancel();
    }
}

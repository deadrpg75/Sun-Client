package com.sunclient.fabric.mixin.perf;

import com.sunclient.module.mods.SolarCore;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * World changes (joining, server switches, dimension changes) end with a forced full garbage collection, which
 * freezes the game for a few hundred milliseconds right as the new world appears. The JVM's own collector frees the
 * old world just as well a moment later, without the pause.
 */
@Mixin(Minecraft.class)
public abstract class MixinPerfWorldChange {
    @Redirect(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", require = 0,
            at = @At(value = "INVOKE", target = "Ljava/lang/System;gc()V"))
    private void sun$gc() {
        if (!SolarCore.worldGc()) System.gc();
    }
}

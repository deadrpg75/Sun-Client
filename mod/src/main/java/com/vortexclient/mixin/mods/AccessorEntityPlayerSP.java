package com.vortexclient.mixin.mods;

import net.minecraft.client.entity.EntityPlayerSP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sun Coach: the sprint state the server was last told about (sprint knockback depends on it). */
@Mixin(EntityPlayerSP.class)
public interface AccessorEntityPlayerSP {
    @Accessor("serverSprintState")
    boolean sun$serverSprint();
}

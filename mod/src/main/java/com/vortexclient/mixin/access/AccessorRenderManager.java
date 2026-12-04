package com.vortexclient.mixin.access;

import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** The player renderers by skin model ("default", "slim"); Forge has getSkinMap(), vanilla keeps the map private. */
@Mixin(RenderManager.class)
public interface AccessorRenderManager {
    @Accessor("skinMap") Map<String, RenderPlayer> sun$skinMap();
}

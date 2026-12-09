package com.sunclient.mixin.render;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererAccess {
    @SuppressWarnings("rawtypes")
    @Invoker("addLayer")
    boolean sunclient$addLayer(RenderLayer layer);
}

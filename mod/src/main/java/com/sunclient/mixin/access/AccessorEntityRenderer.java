package com.sunclient.mixin.access;

import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** EntityRenderer's private loadShader (post effects such as Motion Blur). */
@Mixin(EntityRenderer.class)
public interface AccessorEntityRenderer {
    @Invoker("loadShader") void sun$loadShader(ResourceLocation shader);

    @Accessor("farPlaneDistance") float sun$farPlaneDistance();
}

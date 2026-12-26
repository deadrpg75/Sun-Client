package com.sunclient.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Swaps the picture the game draws into (WorldScaleMixin). */
@Mixin(Minecraft.class)
public interface MainTargetAccess {
    @Mutable @Final @Accessor("mainRenderTarget") void sun$mainTarget(RenderTarget target);
}

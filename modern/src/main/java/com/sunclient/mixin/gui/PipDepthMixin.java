package com.sunclient.mixin.gui;

import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Models drawn into menus (your skin in the lobby, the locker) only kept what lay within 1000 pixels of the screen's
 * depth: a big skin with wings or a cape lost its nearest side. The depth range is made much deeper.
 */
@Mixin(PictureInPictureRenderer.class)
abstract class PipDepthMixin {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/CachedOrthoProjectionMatrixBuffer;<init>(Ljava/lang/String;FFZ)V"), index = 1, require = 0)
    private float sun$near(float near) { return near * 50; }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/CachedOrthoProjectionMatrixBuffer;<init>(Ljava/lang/String;FFZ)V"), index = 2, require = 0)
    private float sun$far(float far) { return far * 50; }
}

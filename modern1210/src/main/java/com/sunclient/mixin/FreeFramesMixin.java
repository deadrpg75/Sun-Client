package com.sunclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sunclient.hooks.FreeFrames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A frame that wasn't copied to the window isn't shown either (FreeFrames). */
@Mixin(RenderSystem.class)
public abstract class FreeFramesMixin {
    @WrapOperation(method = "flipFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwSwapBuffers(J)V", remap = false), require = 0)
    private static void sun$whenReady(long window, Operation<Void> swap) {
        if (!FreeFrames.instead()) swap.call(window);
    }
}

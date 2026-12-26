package com.sunclient.mixin.mods;

import com.sunclient.util.ModelBatch;
import net.minecraft.client.renderer.RenderGlobal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The world's entity loop: armour is queued in it and drawn grouped at its end (see ModelBatch). */
@Mixin(RenderGlobal.class)
public abstract class MixinArmourGroups {
    @Inject(method = "renderEntities", require = 0, at = @At(value = "INVOKE_STRING", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/profiler/Profiler;endStartSection(Ljava/lang/String;)V", args = "ldc=entities"))
    private void sun$open(CallbackInfo ci) { ModelBatch.openGroups(); }

    @Inject(method = "renderEntities", require = 0, at = @At(value = "INVOKE_STRING",
            target = "Lnet/minecraft/profiler/Profiler;endStartSection(Ljava/lang/String;)V", args = "ldc=blockentities"))
    private void sun$close(CallbackInfo ci) { ModelBatch.closeGroups(); }

    @Inject(method = "renderEntities", require = 0, at = @At("RETURN"))
    private void sun$end(CallbackInfo ci) { ModelBatch.closeGroups(); }
}

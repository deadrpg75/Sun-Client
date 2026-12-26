package com.sunclient.mixin.mods;

import com.sunclient.util.ModelBatch;
import net.minecraft.client.model.ModelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Inside a batched model, a part adds its transformed geometry to the batch instead of calling its display list. */
@Mixin(ModelRenderer.class)
public abstract class MixinModelBatch {
    @Inject(method = "render(F)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$batch(float scale, CallbackInfo ci) {
        if (ModelBatch.active() && ModelBatch.part((ModelRenderer) (Object) this, scale)) ci.cancel();
    }
}

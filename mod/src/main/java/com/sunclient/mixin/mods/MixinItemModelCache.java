package com.sunclient.mixin.mods;

import com.sunclient.util.ItemModelCache;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Solar Flare → item model cache: draws an item model from a GPU buffer instead of rebuilding it (see ItemModelCache). */
@Mixin(RenderItem.class)
public abstract class MixinItemModelCache {
    private static final String RENDER_MODEL = "renderModel(Lnet/minecraft/client/resources/model/IBakedModel;ILnet/minecraft/item/ItemStack;)V";

    @Inject(method = RENDER_MODEL, at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$cached(IBakedModel model, int colour, ItemStack stack, CallbackInfo ci) {
        if (ItemModelCache.begin(model, colour, stack) == 1) ci.cancel();
    }

    @Redirect(method = RENDER_MODEL, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()V"), require = 0)
    private void sun$capture(Tessellator t) {
        if (!ItemModelCache.capture(t)) t.draw();
    }

    @Inject(method = RENDER_MODEL, at = @At("RETURN"), require = 0)
    private void sun$recorded(IBakedModel model, int colour, ItemStack stack, CallbackInfo ci) {
        ItemModelCache.end();
    }

    @Inject(method = "onResourceManagerReload", at = @At("HEAD"), require = 0)
    private void sun$reload(net.minecraft.client.resources.IResourceManager rm, CallbackInfo ci) { ItemModelCache.clear(); }
}

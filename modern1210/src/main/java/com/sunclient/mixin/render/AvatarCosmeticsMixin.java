package com.sunclient.mixin.render;

import com.sunclient.cosmetic.LayerCosmetics;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the Sun Client outfit layer to the player renderers. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarCosmeticsMixin {
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Inject(method = "<init>", at = @At("TAIL"))
    private void sunclient$cosmetics(CallbackInfo ci) {
        ((LivingEntityRendererAccess) this).sunclient$addLayer(new LayerCosmetics((AvatarRenderer) (Object) this));
    }
}

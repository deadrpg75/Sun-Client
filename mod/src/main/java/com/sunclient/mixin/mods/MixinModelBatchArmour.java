package com.sunclient.mixin.mods;

import com.sunclient.util.ModelBatch;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Each armour piece (and its overlay and glint passes) is drawn as one batch (see ModelBatch). */
@Mixin(LayerArmorBase.class)
public abstract class MixinModelBatchArmour {
    @Redirect(method = {"renderLayer(Lnet/minecraft/entity/EntityLivingBase;FFFFFFFI)V", "renderGlint"}, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelBase;render(Lnet/minecraft/entity/Entity;FFFFFF)V"))
    private void sun$batched(ModelBase model, Entity e, float a, float b, float c, float d, float f, float scale) {
        boolean on = ModelBatch.begin();
        try { model.render(e, a, b, c, d, f, scale); } finally { if (on) ModelBatch.end(); }
    }
}

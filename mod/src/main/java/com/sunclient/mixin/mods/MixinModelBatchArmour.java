package com.sunclient.mixin.mods;

import com.sunclient.util.ModelBatch;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Each armour piece (and its overlay and glint passes) is drawn as one batch, and inside the world's entity loop
 * queued and drawn together with the same armour of every other entity (see ModelBatch).
 */
@Mixin(LayerArmorBase.class)
public abstract class MixinModelBatchArmour {
    @Redirect(method = "renderLayer(Lnet/minecraft/entity/EntityLivingBase;FFFFFFFI)V", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelBase;render(Lnet/minecraft/entity/Entity;FFFFFF)V"))
    private void sun$batched(ModelBase model, Entity e, float a, float b, float c, float d, float f, float scale) {
        boolean on = ModelBatch.beginArmour(e, false);
        try { model.render(e, a, b, c, d, f, scale); } finally { if (on) ModelBatch.end(); }
    }

    /** The glint moves its texture with the texture matrix, which the queue bakes into its texture coordinates. */
    @Redirect(method = "renderGlint", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelBase;render(Lnet/minecraft/entity/Entity;FFFFFF)V"))
    private void sun$batchedGlint(ModelBase model, Entity e, float a, float b, float c, float d, float f, float scale) {
        boolean on = ModelBatch.beginArmour(e, true);
        try { model.render(e, a, b, c, d, f, scale); } finally { if (on) ModelBatch.end(); }
    }
}

package com.sunclient.mixin.mods;

import com.sunclient.util.NameTagBatch;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Name tags drawn in the world's entity loop are queued and drawn together at its end (see NameTagBatch). */
@Mixin(Render.class)
public abstract class MixinNameTagBatch<T extends Entity> {
    @Shadow @Final protected RenderManager renderManager;
    @Shadow public abstract net.minecraft.client.gui.FontRenderer getFontRendererFromRenderManager();

    @Inject(method = "renderLivingLabel", require = 0, cancellable = true, at = @At("HEAD"))
    private void sun$queue(T entity, String text, double x, double y, double z, int maxDistance, CallbackInfo ci) {
        if (NameTagBatch.queue(entity, renderManager.livingPlayer, getFontRendererFromRenderManager(), text, x, y, z,
                maxDistance, renderManager.playerViewY, renderManager.playerViewX)) ci.cancel();
    }
}

package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraft.client.renderer.entity.state.TntRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** TNT Countdown: the fuse time as a name tag above lit TNT. */
@Mixin(TntRenderer.class)
public abstract class TntRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/PrimedTnt;Lnet/minecraft/client/renderer/entity/state/TntRenderState;F)V", at = @At("TAIL"))
    private void sun$countdown(PrimedTnt tnt, TntRenderState state, float partial, CallbackInfo ci) {
        if (!Modules.TNT.on()) return;
        float sec = Math.max(0, state.fuseRemainingInTicks / 20f);
        int color = sec > 2 ? 0x55FF55 : sec > 1 ? 0xFFFF55 : 0xFF5555;
        String s = Modules.TNT.decimals.on() ? String.format(java.util.Locale.ROOT, "%.1f", sec) : String.valueOf((int) Math.ceil(sec));
        state.nameTag = Component.literal(s).withColor(color);
        state.nameTagAttachment = new Vec3(0, 1.1, 0);
    }
}

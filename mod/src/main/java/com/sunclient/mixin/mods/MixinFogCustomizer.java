package com.sunclient.mixin.mods;

import com.sunclient.module.mods.FogCustomizer;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scales the fog end distance after vanilla sets it up. */
@Mixin(net.minecraft.client.renderer.EntityRenderer.class)
public abstract class MixinFogCustomizer {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void sun$fog(int pass, float partialTicks, CallbackInfo ci) {
        FogCustomizer m = FogCustomizer.INSTANCE;
        if (m == null || !m.isEnabled()) return;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        net.minecraft.entity.Entity view = mc.getRenderViewEntity();
        if (view != null && !m.liquids.on()) {
            net.minecraft.block.material.Material mat = net.minecraft.client.renderer.ActiveRenderInfo.getBlockAtEntityViewpoint(mc.theWorld, view, partialTicks).getMaterial();
            if (mat.isLiquid()) return;
        }
        if (view instanceof net.minecraft.entity.EntityLivingBase && ((net.minecraft.entity.EntityLivingBase) view).isPotionActive(net.minecraft.potion.Potion.blindness)) return;
        float far = ((com.sunclient.mixin.access.AccessorEntityRenderer) (Object) this).sun$farPlaneDistance();
        float end = m.noFog.on() ? far * 100f : far * m.distance.getFloat() / 100f;
        GL11.glFogi(GL11.GL_FOG_MODE, GL11.GL_LINEAR);
        GL11.glFogf(GL11.GL_FOG_START, pass == -1 ? 0f : end * m.start.getFloat() / 100f);
        GL11.glFogf(GL11.GL_FOG_END, end);
    }
}

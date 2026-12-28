package com.sunclient.mixin.mods;

import com.sunclient.module.mods.Skybeat;
import net.minecraft.client.renderer.RenderGlobal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skybeat: the patterned sky (under the sun / moon / stars) and the player, drawn after the vanilla sky so terrain and clouds pass in front. */
@Mixin(RenderGlobal.class)
public abstract class MixinRenderGlobalSky {
    /** Just before the sun texture is bound: the patterned sky goes under the sun, moon and stars. */
    @Inject(method = "renderSky(FI)V", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/texture/TextureManager;bindTexture(Lnet/minecraft/util/ResourceLocation;)V"), require = 0)
    private void sun$skybeatDome(float partialTicks, int pass, CallbackInfo ci) {
        Skybeat.renderDome(partialTicks);
    }

    /** The Rays sky has its own sun: the game's one is drawn with an empty picture. */
    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "renderSky(FI)V", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/texture/TextureManager;bindTexture(Lnet/minecraft/util/ResourceLocation;)V"), require = 0)
    private net.minecraft.util.ResourceLocation sun$noSecondSun(net.minecraft.util.ResourceLocation sun) {
        return Skybeat.INSTANCE != null && Skybeat.INSTANCE.ownSun() ? EMPTY : sun;
    }

    @org.spongepowered.asm.mixin.Unique
    private static final net.minecraft.util.ResourceLocation EMPTY = new net.minecraft.util.ResourceLocation("sun", "textures/empty.png");

    @Inject(method = "renderSky(FI)V", at = @At("RETURN"), require = 0)
    private void sun$skybeat(float partialTicks, int pass, CallbackInfo ci) {
        Skybeat.renderSky(partialTicks);
    }

    /** No clouds in front of the painted sky. */
    @Inject(method = "renderClouds(FI)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$noClouds(float partialTicks, int pass, CallbackInfo ci) {
        if (Skybeat.hidesClouds()) ci.cancel();
    }
}

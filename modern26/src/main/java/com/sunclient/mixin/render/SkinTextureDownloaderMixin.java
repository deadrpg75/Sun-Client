package com.sunclient.mixin.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.sunclient.hooks.SkinPixels;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.core.ClientAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/** 3D Skins: copies each downloaded skin's pixels before it goes to the GPU. */
@Mixin(SkinTextureDownloader.class)
public abstract class SkinTextureDownloaderMixin {
    @Inject(method = "registerTextureInManager", at = @At("HEAD"), require = 0)
    private void sun$copy(ClientAsset.Texture id, NativeImage img, CallbackInfoReturnable<CompletableFuture<ClientAsset.Texture>> cir) {
        try { SkinPixels.put(id.texturePath(), img); } catch (Throwable ignored) {}
    }
}

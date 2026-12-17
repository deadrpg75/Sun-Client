package com.sunclient.compat;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/**
 * 26.4 textures: there is no DynamicTexture any more; a texture is a GPU texture + view + sampler registered under an
 * id through a provider. Ours also frees the GPU texture when the id is released or replaced.
 */
public final class Tex26 {
    private Tex26() {}

    /** Registers (or replaces) the texture under id; the texture manager owns it from now on. */
    public static void register(Identifier id, TextureResources res) {
        Minecraft.getInstance().getTextureManager().registerProvider(id, new Owned(res));
    }

    /** Uploads an image as a new texture under id (the image stays the caller's). */
    public static void register(Identifier id, String label, NativeImage img) {
        register(id, TextureResources.from2dImage(() -> label, img));
    }

    private static final class Owned extends ExternalTextureProvider {
        private final TextureResources res;
        Owned(TextureResources res) { super(res); this.res = res; }
        @Override public void releaseTexture(TextureHandle texture) {
            try { res.close(); } catch (Exception ignored) {}
        }
    }
}

package com.sunclient.mixin.mods;

import com.sunclient.util.FontBatch;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Solar Flare → batch text: a string's characters are drawn with one call (see FontBatch). */
@Mixin(FontRenderer.class)
public abstract class MixinFontBatch {
    private static final String CHARS_DEFAULT = "renderDefaultChar";
    private static final String CHARS_UNICODE = "renderUnicodeChar";

    @Inject(method = "renderStringAtPos", at = @At("HEAD"), require = 0)
    private void sun$start(String text, boolean shadow, CallbackInfo ci) { FontBatch.start(); }

    @Inject(method = "renderStringAtPos", at = @At("RETURN"), require = 0)
    private void sun$stop(String text, boolean shadow, CallbackInfo ci) { FontBatch.stop(); }

    // underline / strikethrough are drawn through the Tessellator with the texture off: draw the characters first
    @Inject(method = "renderStringAtPos", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/Tessellator;getInstance()Lnet/minecraft/client/renderer/Tessellator;"))
    private void sun$lines(String text, boolean shadow, CallbackInfo ci) { FontBatch.flush(); }

    @Inject(method = "doDraw", require = 0, remap = false, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/Tessellator;func_178181_a()Lnet/minecraft/client/renderer/Tessellator;"))
    private void sun$linesForge(float width, CallbackInfo ci) { FontBatch.flush(); }

    @Redirect(method = {"renderString", "renderStringAtPos"}, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GlStateManager;color(FFFF)V"))
    private void sun$color(float r, float g, float b, float a) { FontBatch.color(r, g, b, a); }

    // Forge's and OptiFine's own method: its argument is the colour whatever the names inside are (with OptiFine on
    // Legacy Fabric they differ, and shadows used to come out as bright as the text)
    @Inject(method = "setColor", require = 0, remap = false, at = @At("HEAD"))
    private void sun$colorForge(float r, float g, float b, float a, CallbackInfo ci) { FontBatch.note(r, g, b, a); }

    @Inject(method = "bindTexture", at = @At("HEAD"), require = 0, remap = false)
    private void sun$bind(ResourceLocation location, CallbackInfo ci) { FontBatch.bind(location); }

    // without Forge the font binds through the TextureManager itself
    @Redirect(method = {CHARS_DEFAULT, "loadGlyphTexture"}, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureManager;bindTexture(Lnet/minecraft/util/ResourceLocation;)V"))
    private void sun$bindVanilla(net.minecraft.client.renderer.texture.TextureManager tm, ResourceLocation location) {
        FontBatch.bind(location);
        tm.bindTexture(location);
    }

    @Redirect(method = {CHARS_DEFAULT, CHARS_UNICODE}, require = 0, at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glBegin(I)V", remap = false))
    private void sun$begin(int mode) { FontBatch.glBegin(mode); }

    @Redirect(method = {CHARS_DEFAULT, CHARS_UNICODE}, require = 0, at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glTexCoord2f(FF)V", remap = false))
    private void sun$tex(float s, float t) { FontBatch.glTexCoord2f(s, t); }

    @Redirect(method = {CHARS_DEFAULT, CHARS_UNICODE}, require = 0, at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glVertex3f(FFF)V", remap = false))
    private void sun$vertex(float x, float y, float z) { FontBatch.glVertex3f(x, y, z); }

    @Redirect(method = {CHARS_DEFAULT, CHARS_UNICODE}, require = 0, at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glEnd()V", remap = false))
    private void sun$end() { FontBatch.glEnd(); }
}

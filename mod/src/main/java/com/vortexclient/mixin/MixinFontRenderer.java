package com.vortexclient.mixin;

import com.vortexclient.gui.Theme;
import net.minecraft.client.gui.FontRenderer;
import org.spongepowered.asm.mixin.Mixin;
import com.vortexclient.gui.font.MenuFont;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Light themes: while a vanilla menu is drawn on the light backdrop, its white and grey text is
 * recoloured to the theme's ink and drawn without the dark shadow. Coloured text is left alone.
 */
@Mixin(FontRenderer.class)
public abstract class MixinFontRenderer {
    /** HD text: Minecraft's menus use the sharp Vortex font while Theme.hdMenus is set (see ClientEvents). */
    @Inject(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), cancellable = true)
    private void vortex$hdDraw(String text, float x, float y, int color, boolean shadow, CallbackInfoReturnable<Integer> cir) {
        if ((Theme.hdMenus || Theme.hdHud) && MenuFont.canDraw(text)) cir.setReturnValue(MenuFont.draw(com.vortexclient.module.mods.NickHider.apply(text), x, y, color, shadow));
    }

    @Inject(method = "getStringWidth", at = @At("HEAD"), cancellable = true)
    private void vortex$hdWidth(String text, CallbackInfoReturnable<Integer> cir) {
        if ((Theme.hdMenus || Theme.hdHud) && MenuFont.canDraw(text)) cir.setReturnValue((int) Math.ceil(MenuFont.width(com.vortexclient.module.mods.NickHider.apply(text))));
    }

    @Inject(method = "getCharWidth", at = @At("HEAD"), cancellable = true)
    private void vortex$hdChar(char c, CallbackInfoReturnable<Integer> cir) {
        if ((Theme.hdMenus || Theme.hdHud) && c != '§' && MenuFont.canDraw(String.valueOf(c))) cir.setReturnValue(Math.round(MenuFont.charWidth(c)));
    }

    /** Nick Hider: your name becomes your nickname in everything drawn. */
    @ModifyVariable(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private String vortex$nick(String text) { return com.vortexclient.module.mods.NickHider.apply(text); }

    @ModifyVariable(method = "getStringWidth", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private String vortex$nickWidth(String text) { return com.vortexclient.module.mods.NickHider.apply(text); }

    @ModifyVariable(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int vortex$color(int color) {
        return Theme.remapActive ? Theme.remapText(color) : color;
    }

    @ModifyVariable(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean vortex$shadow(boolean shadow) {
        return !Theme.remapActive && shadow;
    }
}

package com.sunclient.mixin;

import com.sunclient.gui.Theme;
import net.minecraft.client.gui.FontRenderer;
import org.spongepowered.asm.mixin.Mixin;
import com.sunclient.gui.font.MenuFont;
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
    /** HD text: Minecraft's menus use the sharp Sun font while Theme.hdMenus is set (see ClientEvents). */
    @Inject(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), cancellable = true)
    private void sun$hdDraw(String text, float x, float y, int color, boolean shadow, CallbackInfoReturnable<Integer> cir) {
        if ((Theme.hdMenus || Theme.hdHud) && MenuFont.canDraw(text)) cir.setReturnValue(MenuFont.draw(com.sunclient.module.mods.NickHider.apply(text), x, y, color, shadow));
    }

    @Inject(method = "getStringWidth", at = @At("HEAD"), cancellable = true)
    private void sun$hdWidth(String text, CallbackInfoReturnable<Integer> cir) {
        if ((Theme.hdMenus || Theme.hdHud) && MenuFont.canDraw(text)) cir.setReturnValue((int) Math.ceil(MenuFont.width(com.sunclient.module.mods.NickHider.apply(text))));
    }

    @Inject(method = "getCharWidth", at = @At("HEAD"), cancellable = true)
    private void sun$hdChar(char c, CallbackInfoReturnable<Integer> cir) {
        if ((Theme.hdMenus || Theme.hdHud) && c != '§' && MenuFont.canDraw(String.valueOf(c))) cir.setReturnValue(Math.round(MenuFont.charWidth(c)));
    }

    /** Nick Hider: your name becomes your nickname in everything drawn. */
    @ModifyVariable(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private String sun$nick(String text) { return com.sunclient.module.mods.NickHider.apply(text); }

    @ModifyVariable(method = "getStringWidth", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private String sun$nickWidth(String text) { return com.sunclient.module.mods.NickHider.apply(text); }

    @ModifyVariable(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int sun$color(int color) {
        return Theme.remapActive ? Theme.remapText(color) : color;
    }

    @ModifyVariable(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean sun$shadow(boolean shadow) {
        return !Theme.remapActive && shadow;
    }
}

package com.vortexclient.mixin;

import com.vortexclient.gui.RenderUtil;
import com.vortexclient.gui.SliderValues;
import com.vortexclient.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every vanilla button (and slider) is drawn in the Vortex cream style instead of the stone texture. */
@Mixin(GuiButton.class)
public abstract class MixinGuiButton extends Gui {
    @Shadow public int xPosition;
    @Shadow public int yPosition;
    @Shadow public int width;
    @Shadow public int height;
    @Shadow public boolean visible;
    @Shadow public boolean enabled;
    @Shadow protected boolean hovered;
    @Shadow public String displayString;
    @Shadow(remap = false) public int packedFGColour; // added by Forge

    @Shadow protected abstract void mouseDragged(Minecraft mc, int mouseX, int mouseY);

    /** Every button uses the click sound picked in Vortex Settings. */
    @Inject(method = "playPressSound", at = @At("HEAD"), cancellable = true)
    private void vortex$click(net.minecraft.client.audio.SoundHandler handler, CallbackInfo ci) {
        ci.cancel();
        com.vortexclient.util.UiSound.click();
    }

    @Inject(method = "drawButton", at = @At("HEAD"), cancellable = true)
    private void vortex$drawButton(Minecraft mc, int mouseX, int mouseY, CallbackInfo ci) {
        ci.cancel();
        if (!visible) return;
        hovered = mouseX >= xPosition && mouseY >= yPosition && mouseX < xPosition + width && mouseY < yPosition + height;

        GuiButton self = (GuiButton) (Object) this;
        boolean known = SliderValues.isKnown(self);
        if (known) {
            // let the slider update its value, but hide the vanilla knob it draws
            GL11.glColorMask(false, false, false, false);
            mouseDragged(mc, mouseX, mouseY);
            GL11.glColorMask(true, true, true, true);
        }
        int text = Theme.button(xPosition, yPosition, width, height, hovered, enabled, known ? SliderValues.get(self) : -1f);
        if (!known) mouseDragged(mc, mouseX, mouseY); // unknown sliders keep their own knob

        if (packedFGColour != 0 && enabled) text = packedFGColour | 0xFF000000;
        String s = displayString;
        int max = width - 6;
        if (mc.fontRendererObj.getStringWidth(s) > max) s = mc.fontRendererObj.trimStringToWidth(s, max - 6) + "...";
        RenderUtil.textCentered(s, xPosition + width / 2f, yPosition + (height - 8) / 2f, text);
    }
}

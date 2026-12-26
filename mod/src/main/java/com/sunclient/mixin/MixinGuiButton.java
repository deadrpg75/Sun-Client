package com.sunclient.mixin;

import com.sunclient.gui.RenderUtil;
import com.sunclient.gui.SliderValues;
import com.sunclient.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every vanilla button (and slider) is drawn in the Sun cream style instead of the stone texture. */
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
    /** Forge adds GuiButton.packedFGColour (a mod's text colour for its button); Legacy Fabric has no such field. */
    private static final java.lang.reflect.Field PACKED_FG = forgeField();

    private static java.lang.reflect.Field forgeField() {
        try { return net.minecraft.client.gui.GuiButton.class.getField("packedFGColour"); } catch (Throwable t) { return null; }
    }

    private int sun$packedFg() {
        try { return PACKED_FG == null ? 0 : PACKED_FG.getInt(this); } catch (Throwable t) { return 0; }
    }

    @Shadow protected abstract void mouseDragged(Minecraft mc, int mouseX, int mouseY);

    /** Every button uses the click sound picked in Sun Settings. */
    @Inject(method = "playPressSound", at = @At("HEAD"), cancellable = true)
    private void sun$click(net.minecraft.client.audio.SoundHandler handler, CallbackInfo ci) {
        ci.cancel();
        com.sunclient.util.UiSound.click();
    }

    private boolean sun$remap;

    @Inject(method = "drawButton", at = @At("RETURN"))
    private void sun$drawn(Minecraft mc, int mouseX, int mouseY, CallbackInfo ci) {
        if (sun$remap) { Theme.remapActive = true; sun$remap = false; }
    }

    @Inject(method = "drawButton", at = @At("HEAD"), cancellable = true)
    private void sun$drawButton(Minecraft mc, int mouseX, int mouseY, CallbackInfo ci) {
        if (!com.sunclient.gui.Radial.following && com.sunclient.util.PackButtons.on()) {     // the pack's own texture, with its white text
            sun$remap = Theme.remapActive;
            Theme.remapActive = false;
            return;
        }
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
        if (com.sunclient.gui.Radial.following) return;
        int text = Theme.button(xPosition, yPosition, width, height, hovered, enabled, known ? SliderValues.get(self) : -1f);
        if (!known) mouseDragged(mc, mouseX, mouseY); // unknown sliders keep their own knob

        int packed = sun$packedFg();
        if (packed != 0 && enabled) text = packed | 0xFF000000;
        String s = displayString;
        int max = width - 6;
        if (mc.fontRendererObj.getStringWidth(s) > max) s = mc.fontRendererObj.trimStringToWidth(s, max - 6) + "...";
        RenderUtil.textCentered(s, xPosition + width / 2f, yPosition + (height - 8) / 2f, text);
    }
}

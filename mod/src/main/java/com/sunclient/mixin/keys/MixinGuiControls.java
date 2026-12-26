package com.sunclient.mixin.keys;

import com.sunclient.util.Chords;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiControls;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Controls: one key, or two held together. Esc clears, as always. */
@Mixin(GuiControls.class)
public abstract class MixinGuiControls {
    @Shadow public KeyBinding buttonId;
    @Shadow public long time;
    @Unique private final Chords.Picker sun$picker = new Chords.Picker();

    @Unique private void sun$done() {
        buttonId = null;
        sun$picker.first = 0;
        time = Minecraft.getSystemTime();      // the key just chosen shouldn't also do its job
    }

    @Inject(method = "keyTyped", at = @At("HEAD"), cancellable = true)
    private void sun$key(char c, int key, CallbackInfo ci) {
        if (buttonId == null) return;
        ci.cancel();
        if (key == Keyboard.KEY_ESCAPE && sun$picker.first == 0) { Chords.single(buttonId, Keyboard.KEY_NONE); sun$done(); return; }
        int code = key != 0 ? key : c > 0 ? c + 256 : 0;
        if (sun$picker.first == 0 && code > 255) { Chords.single(buttonId, code); sun$done(); return; }   // keys Java has no number for: alone only
        if (sun$picker.press(buttonId, code)) sun$done();
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void sun$mouse(int x, int y, int button, CallbackInfo ci) {
        if (buttonId == null) return;
        ci.cancel();
        if (sun$picker.press(buttonId, button - 100)) sun$done();
    }

    @Inject(method = "drawScreen", at = @At("HEAD"))
    private void sun$frame(int x, int y, float t, CallbackInfo ci) {
        if (buttonId == null) sun$picker.first = 0;
        else if (sun$picker.poll(buttonId)) sun$done();
        com.sunclient.gui.KeyCapture.controls = buttonId == null ? 0 : sun$picker.first;
    }

    /** Reset all. */
    @Inject(method = "actionPerformed", at = @At("HEAD"))
    private void sun$reset(GuiButton b, CallbackInfo ci) {
        if (b.id == 201) for (KeyBinding k : Minecraft.getMinecraft().gameSettings.keyBindings) Chords.drop(k);
    }
}

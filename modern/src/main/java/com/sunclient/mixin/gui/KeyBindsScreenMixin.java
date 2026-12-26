package com.sunclient.mixin.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.sunclient.hooks.Chords;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Controls: one key, or two held together. Esc clears, as always. */
@Mixin(KeyBindsScreen.class)
public abstract class KeyBindsScreenMixin implements Chords.Controls {
    @Shadow public KeyMapping selectedKey;
    @Shadow public long lastKeySelection;
    @Shadow private KeyBindsList keyBindsList;
    @Unique private final Chords.Picker sun$picker = new Chords.Picker();

    @Unique private void sun$done() {
        selectedKey = null;
        sun$picker.first = null;
        lastKeySelection = net.minecraft.util.Util.getMillis();      // the key just chosen shouldn't also do its job
        keyBindsList.resetMappingAndUpdateButtons();
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void sun$key(KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
        if (selectedKey == null || e.isEscape() && sun$picker.first == null) return;
        cir.setReturnValue(true);
        if (sun$picker.press(selectedKey, InputConstants.getKey(e))) sun$done();
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void sun$mouse(MouseButtonEvent e, boolean twice, CallbackInfoReturnable<Boolean> cir) {
        if (selectedKey == null || sun$picker.first == null) return;
        cir.setReturnValue(true);
        if (sun$picker.press(selectedKey, InputConstants.Type.MOUSE.getOrCreate(e.button()))) sun$done();
    }

    @Override public void sun$poll() {
        if (selectedKey == null) sun$picker.first = null;
        else if (sun$picker.poll(selectedKey)) sun$done();
    }
}

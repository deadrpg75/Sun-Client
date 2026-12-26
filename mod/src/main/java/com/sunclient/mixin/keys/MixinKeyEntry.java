package com.sunclient.mixin.keys;

import com.sunclient.gui.KeyCapture;
import com.sunclient.util.Chords;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiControls;
import net.minecraft.client.gui.GuiKeyBindingList;
import net.minecraft.client.settings.KeyBinding;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A row of Controls shows both keys, and its Reset ends the pair. */
@Mixin(GuiKeyBindingList.KeyEntry.class)
public abstract class MixinKeyEntry {
    @Shadow @Final private KeyBinding keybinding;
    @Shadow @Final private GuiButton btnChangeKeyBinding;
    @Shadow @Final private GuiButton btnReset;

    @Inject(method = "drawEntry", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiButton;drawButton(Lnet/minecraft/client/Minecraft;II)V"))
    private void sun$names(int slot, int x, int y, int w, int h, int mx, int my, boolean selected, CallbackInfo ci) {
        Minecraft mc = Minecraft.getMinecraft();
        boolean picking = mc.currentScreen instanceof GuiControls && ((GuiControls) mc.currentScreen).buttonId == keybinding;
        if (Chords.of(keybinding) != null) {
            btnReset.enabled = true;
            btnChangeKeyBinding.displayString = picking ? "> " + Chords.name(keybinding) + " <" : Chords.name(keybinding);
        }
        if (picking && KeyCapture.controls != 0) btnChangeKeyBinding.displayString = "> " + Chords.name(KeyCapture.controls) + " + ... <";
    }

    @Inject(method = "mousePressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/settings/GameSettings;setOptionKeyBinding(Lnet/minecraft/client/settings/KeyBinding;I)V"))
    private void sun$reset(int slot, int x, int y, int e, int rx, int ry, CallbackInfoReturnable<Boolean> cir) { Chords.drop(keybinding); }
}

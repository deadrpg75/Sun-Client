package com.sunclient.mixin.keys;

import com.sunclient.util.Chords;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.settings.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Inventories compare key codes themselves: close, drop, pick block and the hotbar keys. */
@Mixin(GuiContainer.class)
public abstract class MixinChordInventory {
    @Redirect(method = {"keyTyped", "checkHotbarKeys", "mouseClicked", "mouseReleased"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/settings/KeyBinding;getKeyCode()I"), require = 0)
    private int sun$code(KeyBinding k) { return Chords.now(k); }
}

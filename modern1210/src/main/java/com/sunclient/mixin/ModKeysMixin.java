package com.sunclient.mixin;

import com.sunclient.hooks.LiveGame;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

/** Fabric closes its key list once the game has started; a mod that joins later may still add its keys. */
@Pseudo
@Mixin(targets = {"net.fabricmc.fabric.impl.client.keybinding.KeyBindingRegistryImpl", "net.fabricmc.fabric.impl.client.keymapping.KeyMappingRegistryImpl"}, remap = false)
public abstract class ModKeysMixin {
    @Redirect(method = {"registerKeyBinding", "registerKeyMapping"}, require = 0, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/client/Minecraft;options:Lnet/minecraft/client/Options;", remap = true))
    private static Options sun$late(Minecraft mc, KeyMapping key) {
        LiveGame.asked(key);
        return LiveGame.joining ? null : mc.options;
    }
}

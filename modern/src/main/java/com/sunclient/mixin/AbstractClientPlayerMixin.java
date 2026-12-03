package com.sunclient.mixin;

import com.sunclient.util.Skins;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Offline accounts: you wear the skin Sun Client looked up (the launcher's "Skin from", or your name's); Sun Client capes. */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void sun$skin(CallbackInfoReturnable<PlayerSkin> cir) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        PlayerSkin s = cir.getReturnValue();
        if (self == mc.player) { PlayerSkin b = Skins.borrowed(); if (b != null) s = b; }
        // Sun Client capes: yours, and other Sun Client players' (looked up through SunNet)
        PlayerSkin c = com.sunclient.util.Cosmetics.withCape(self.getGameProfile().name(), s);
        if (c != s || self == mc.player) cir.setReturnValue(c);
    }
}

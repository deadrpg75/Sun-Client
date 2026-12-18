package com.sunclient.mixin;

import com.sunclient.module.Modules;
import com.sunclient.util.Cosmetics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tab list: Nick Hider, and the ☀ by Sun Client players. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void sun$name(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        Component c = Modules.NICK_HIDER.tab(cir.getReturnValue());
        c = Cosmetics.nameTag(info.getProfile().name(), c);
        c = Modules.TIER_TAGGER.decorate(info.getProfile().id(), c, true);
        if (c != cir.getReturnValue()) cir.setReturnValue(c);
    }
}

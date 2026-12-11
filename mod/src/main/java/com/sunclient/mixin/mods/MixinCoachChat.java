package com.sunclient.mixin.mods;

import com.sunclient.module.mods.SunCoach;
import net.minecraft.client.entity.EntityPlayerSP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** /sunparty invites to your Sun Client party; /coach messages are answered by Sun Coach on your computer and never sent to the server. */
@Mixin(EntityPlayerSP.class)
public abstract class MixinCoachChat {
    @Inject(method = "sendChatMessage", at = @At("HEAD"), cancellable = true)
    private void sun$coach(String message, CallbackInfo ci) {
        if (SunCoach.onSend(message) || com.sunclient.util.PartyCommand.onSend(message)
                || com.sunclient.module.mods.ScreenshotUploader.onSend(message)) ci.cancel();
    }
}

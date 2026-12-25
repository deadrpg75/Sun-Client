package com.sunclient.mixin;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MusicTicker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Title music" off in Sun Settings: no music on the title screen and its menus. */
@Mixin(MusicTicker.class)
public abstract class MixinMusicTicker {
    @Shadow private ISound currentMusic;

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void sun$titleMusic(CallbackInfo ci) {
        Minecraft mc = Minecraft.getMinecraft();
        // a minigame plays its own music
        if (!com.sunclient.minigame.GameSound.active() && (mc.theWorld != null || ClientSettings.get().menuMusic)) return;
        ci.cancel();
        if (currentMusic != null) {
            mc.getSoundHandler().stopSound(currentMusic);
            currentMusic = null;
        }
    }
}

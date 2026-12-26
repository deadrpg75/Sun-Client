package com.sunclient.hooks;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;

/**
 * Solar Settings → Sound → Mute when unfocused: the game goes quiet while its window isn't in front.
 * Uses the sound engine's own master gain (unused by vanilla), so your volume settings are never changed.
 */
public final class BackgroundMute {
    private static float gain = 1;
    private static int ticks;

    private BackgroundMute() {}

    public static void tick(Minecraft mc) {
        if (mc.getSoundManager() == null) return;
        boolean quiet = ClientSettings.get().muteUnfocused && !mc.isWindowActive();
        float target = quiet ? 0 : 1;
        float before = gain;
        gain = target > gain ? Math.min(target, gain + 0.2f) : Math.max(target, gain - 0.25f);
        // apply while fading, and once a second while muted (stopping all sounds clears the gain)
        if (gain != before || (gain < 1 && ++ticks % 20 == 0)) org.lwjgl.openal.AL10.alListenerf(org.lwjgl.openal.AL10.AL_GAIN, gain * mc.options.getSoundSourceVolume(SoundSource.MASTER));
    }
}

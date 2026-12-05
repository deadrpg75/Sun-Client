package com.vortexclient.util;

import com.vortexclient.config.ClientSettings;
import com.vortexclient.event.SubscribeEvent;
import com.vortexclient.event.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundCategory;
import org.lwjgl.opengl.Display;

/**
 * Solar Settings → Sound → Mute when unfocused: the game goes quiet while its window isn't in front.
 * Fades the master volume over a few ticks; your Minecraft volume setting is never changed.
 */
public final class BackgroundMute {
    public static final BackgroundMute INSTANCE = new BackgroundMute();

    private float gain = 1;
    private int ticks;

    private BackgroundMute() {}

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.getSoundHandler() == null) return;
        boolean quiet = ClientSettings.get().muteUnfocused && !Display.isActive();
        float target = quiet ? 0 : 1;
        float before = gain;
        gain = target > gain ? Math.min(target, gain + 0.2f) : Math.max(target, gain - 0.25f);
        // apply while fading, and once a second while muted (a sound system restart resets the master volume)
        if (gain != before || (gain < 1 && ++ticks % 20 == 0)) {
            float master = mc.gameSettings.getSoundLevel(SoundCategory.MASTER);
            mc.getSoundHandler().setSoundLevel(SoundCategory.MASTER, master * gain);
        }
    }
}

package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Menu click sound picked in Solar Settings (Sun Client screens and every vanilla button). */
public final class UiSound {
    private UiSound() {}

    public static void click() { play(ClientSettings.get().clickSound); }

    public static void play(String style) {
        float vol = ClientSettings.get().uiVolume / 100f;
        if (vol <= 0 || "Off".equals(style)) return;
        SoundEvent e; float pitch, volume;
        if ("Soft".equals(style)) { e = SoundEvents.UI_BUTTON_CLICK.value(); pitch = 1.6f; volume = 0.35f; }
        else if ("Pop".equals(style)) { e = SoundEvents.ITEM_PICKUP; pitch = 1.3f; volume = 0.5f; }
        else if ("Chime".equals(style)) { e = SoundEvents.NOTE_BLOCK_PLING.value(); pitch = 1.6f; volume = 0.4f; }
        else { e = SoundEvents.UI_BUTTON_CLICK.value(); pitch = 1f; volume = 0.25f; }
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(e), pitch, volume * vol));
    }
}
